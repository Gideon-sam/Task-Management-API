# Developer guide

This guide covers running the API, its endpoints, the tests, the pipelines, and the AWS server. For an overview and the live link, see the [project README](../README.md).

## Run the API

Install JDK 17 or later and a database server. The API always uses a real database.

| Database | When to use it | How to start it |
| --- | --- | --- |
| **MySQL** (default) | Local development, the same database as the live server. | See [MySQL on your computer](#mysql-on-your-computer) |
| **PostgreSQL** | Running against a PostgreSQL server instead. | See [PostgreSQL](#postgresql) |
| **Amazon RDS** | The live server. It runs with the `rds` profile. | See [AWS server](#aws-server) |

The API listens on `http://localhost:8081`. Open `http://localhost:8081/actuator/health` to check that it is running. In front of it, [nginx](#nginx-and-the-rate-limit) listens on 8080 and limits each client to 5 requests a second.

Before the first run, create the key pair that signs login tokens. Run this once from `task-management-api` in Git Bash (Git for Windows includes `openssl`):

```bash
mkdir keys
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out keys/jwt-private.pem
openssl pkey -in keys/jwt-private.pem -pubout -out keys/jwt-public.pem
```

Git ignores `keys/` and every `.pem` file. Never commit the private key: anyone who has it can sign tokens. To keep the keys elsewhere, set `JWT_PRIVATE_KEY` and `JWT_PUBLIC_KEY`, for example `file:C:/secrets/jwt-private.pem`.

### MySQL on your computer

1. As a MySQL administrator, create the database, the app's user and the tables:

   ```sql
   CREATE DATABASE task_management_db;
   CREATE USER 'growfin_app'@'localhost' IDENTIFIED BY 'choose_a_password';
   GRANT SELECT, INSERT, UPDATE, DELETE ON task_management_db.* TO 'growfin_app'@'localhost';
   USE task_management_db;
   SOURCE database/mysql/schema.sql;
   ```

2. Copy `.env.mysql.example` to `.env.mysql` and put the same password in `MYSQL_PASSWORD`.
3. From the outer folder, run `.\run.cmd`. MySQL is the default profile, so no option is needed. You can also run `.\mvnw.cmd spring-boot:run` from `task-management-api`.

The `mysql` and `rds` profiles only validate the tables. They never change them, so the schema file is the single source of truth.

A database created before idempotency keys and email jobs existed needs [add-email-jobs-and-idempotency-keys.sql](database/mysql/add-email-jobs-and-idempotency-keys.sql) run once, as an account that can change tables. It adds the `idempotency_keys` and `email_jobs` tables and replaces the index on `status` with one on `(status, id)`, which cursor paging uses.

A database created before login existed needs [add-user-password.sql](database/mysql/add-user-password.sql) run once in the same way. It adds the `password_hash` column. Users created before then have no password and cannot log in until they are created again.

### PostgreSQL

1. Create an empty database, for example `task_management_db`.
2. Copy `.env.example` to `.env` in `task-management-api` and enter your connection details.
3. From the outer folder, run:

   ```powershell
   .\run.cmd "-Dspring-boot.run.profiles=postgres"
   ```

This profile lets Hibernate create and update the tables.

Git ignores every `.env` file except the `*.example` templates. Never commit a real password.

## API reference

Send JSON with `Content-Type: application/json` for POST, PUT and PATCH. The [Postman collection](postman/task_management_api.postman_collection.json) has a ready-made request for every row, 38 error cases, 9 security requests, and 12 requests for idempotency, paging and email jobs. It logs in for you and sends the token with every later request. Set its `baseUrl` variable to `http://localhost:8081` (the app), `http://localhost:8080` (through nginx), or `http://13.238.83.116:9001` for the live server.

| Method and path | What it does |
| --- | --- |
| POST `/api/auth/login` | Checks `username` (the user's email) and `password`. Returns 200 with `accessToken`, `tokenType` (`Bearer`) and `expiresIn` (900 seconds). Open, no token needed. |
| POST `/api/users` | Signs up a user from `name`, `email` and `password` (8 to 72 characters). Returns 201 with the user and a `Location` header. The password is stored only as a BCrypt hash and never returned. Open, no token needed. |
| GET `/api/users` | Returns all users. |
| GET `/api/users/{id}` | Returns one user, or 404. |
| GET `/api/users/search?email=gideon.samuel@gmail.com` | Finds a user by email, ignoring upper and lower case. Returns 404 if there is none. |
| PUT `/api/users/{id}` | Replaces the user's name and email. |
| DELETE `/api/users/{id}` | Deletes the user. Returns 409 while the user still has tasks. |
| POST `/api/tasks` | Creates a task from `title`, `dueDate`, `assignedUserId` and `priority`. `description` is optional. `status` defaults to `PENDING`. Returns 201. Also queues an email to the assignee. The optional `Idempotency-Key` header (a UUID) makes retries safe, see below. |
| GET `/api/tasks` | Returns one page: `{"items": [...], "nextCursor": "..."}`, newest first. `limit` sets the page size (default 20, at most 100). To get the next page, send `after=<nextCursor>`; `nextCursor` is `null` on the last page. The optional filters `status`, `priority`, `userId` and `title` can be combined. `title` matches part of the title, ignoring case. |
| GET `/api/tasks/{id}` | Returns one task, or 404. |
| GET `/api/tasks/status/{status}` | Returns the tasks with that status. |
| GET `/api/tasks/user/{userId}` | Returns the user's tasks, or 404 if the user does not exist. |
| PUT `/api/tasks/{id}` | Replaces every editable field, including `status`. Leaving out `description` clears it. |
| PATCH `/api/tasks/{id}/status` | Changes only the status, for example `{"status":"COMPLETED"}`. |
| DELETE `/api/tasks/{id}` | Deletes the task. |
| GET `/api/admin/jobs?status=DEAD` | Lists email jobs, oldest first. `status` is `PENDING`, `DONE` or `DEAD`; leave it out to list every job. |
| POST `/api/admin/jobs/{id}/retry` | Puts a `DEAD` job back to `PENDING` with 5 new attempts. Any other job returns 409. |
| POST `/mock/email` | The fake email provider (see below). Open without a token, but nginx does not forward `/mock`, so only the server itself can call it. |

### Idempotency, paging and email jobs

**Idempotency-Key.** A client that is not sure its `POST /api/tasks` arrived can send it again. With an `Idempotency-Key` header, the retry does not create a second task:

- The first request with a key creates the task and saves the key, a fingerprint of the body, and the task ID in `idempotency_keys`.
- The same key with the same body returns 201 with the same task. The same key with a different body returns **422**. A key that is not a UUID returns 400.
- The key is the table's primary key, so the database refuses a second row. If two requests with the same key arrive at the same moment, the second one gets a `DataIntegrityViolationException`. Its transaction is rolled back, task included, and it answers with the first request's task.
- Keys expire after 24 hours. An expired key counts as new, and a scheduled job deletes old keys once an hour.

**Cursor paging.** `GET /api/tasks` reads `WHERE id < :after ORDER BY id DESC` and asks for one row more than `limit`, to know whether another page exists. New tasks get bigger IDs, so creating tasks while someone pages never makes a task repeat or disappear. The `(status, id)` index serves the `status` filter in the same order.

**Email jobs (the outbox pattern).**

```text
POST /api/tasks ──► one transaction: save the task + save an email job (PENDING) ──► 201 straight away
EmailWorker, every second ──► up to 10 due PENDING jobs ──► POST /mock/email (Idempotency-Key = job ID)
    success ──► DONE
    failure ──► attempts + 1, next try in 2^attempts seconds (2, 4, 8, 16) ──► after 5 failures: DEAD
```

- The API never calls the provider, so a slow or broken provider never slows it down.
- Taking at most 10 jobs a run is the backpressure. No database transaction is open while the provider is called.
- The job ID is sent as the provider's `Idempotency-Key`. If the app stops after sending but before marking the job DONE, the job is sent again with the same key, and the provider ignores it.
- `DEAD` jobs are the dead letter queue: list them with `GET /api/admin/jobs?status=DEAD` and retry one with `POST /api/admin/jobs/{id}/retry`.
- A **circuit breaker** (`CircuitBreaker`) protects the provider. After 5 failures in a row it opens: the worker stops calling the provider for 30 seconds, and the waiting jobs stay `PENDING` without using up attempts. Then one trial call goes through: success closes the circuit, failure opens it for another 30 seconds. Settings: `email.circuit.failures` (5) and `email.circuit.open-seconds` (30).

**The fake provider** (`MockEmailController`) logs each email it "sends" with its key, and ignores a key it has already seen. Two settings break it on purpose; set them as environment variables and restart the app:

| Setting | Environment variable | Example |
| --- | --- | --- |
| `mock.failure-rate` | `MOCK_FAILURE_RATE` | `0.3` fails 30% of calls with 500, `1` fails all of them |
| `mock.delay-ms` | `MOCK_DELAY_MS` | `3000` waits 3 seconds before answering |

To watch a job die and come back: start the app with `MOCK_FAILURE_RATE=1`, create a task, and watch the log show attempts 1 to 4 and then `DEAD` (about 30 seconds). That 5th failure in a row also opens the circuit (`Circuit OPEN` in the log). Restart with `MOCK_FAILURE_RATE=0`, call `POST /api/admin/jobs/{id}/retry`, and the log shows one `MOCK EMAIL sent` line. To use a real provider instead, set `EMAIL_PROVIDER_URL`.

### Log in and use the token

Every other `/api/` request needs the token from login in an `Authorization` header:

```bash
curl -X POST http://localhost:8081/api/users -H "Content-Type: application/json" \
  -d '{"name":"Gideon Samuel","email":"gideon.samuel@gmail.com","password":"Choose-a-password-1"}'
curl -X POST http://localhost:8081/api/auth/login -H "Content-Type: application/json" \
  -d '{"username":"gideon.samuel@gmail.com","password":"Choose-a-password-1"}'
curl http://localhost:8081/api/tasks -H "Authorization: Bearer <accessToken>"
```

- The token is a JWT signed with RS256 using the private key. Its `sub` claim is the user's ID, `iss` is `growfin-task-api`, and it expires 15 minutes after login.
- The app checks every request with the public key: the signature, the expiry and the issuer. A missing, invalid or expired token returns **401** with the usual JSON error body.
- A wrong username or password also returns 401, with the same message for both, so nobody can find out which emails exist.
- **403**: only the user a task is assigned to can update (PUT or PATCH) or delete it. Anyone who is logged in can read it.
- The API is stateless: it creates no session and sets no cookie. Each request carries its own token.
- Open without a token: `POST /api/auth/login`, `POST /api/users` (sign-up) and `GET /actuator/health`.

Rules for input:

- IDs are positive numbers. Dates use `YYYY-MM-DD`.
- `status` is `PENDING`, `IN_PROGRESS` or `COMPLETED`. `priority` is `LOW`, `MEDIUM` or `HIGH`.
- Emails must be Gmail addresses. An email that another user already has returns 409.
- Unknown JSON fields, numbers sent as text, and other invalid input return 400.
- Every error has the same JSON shape: `status`, `error`, `message`, `path` and `timestamp`. The one exception is nginx's 429, described below.

## nginx and the rate limit

[nginx/nginx.conf](nginx/nginx.conf) puts nginx in front of the app:

- It listens on **8080** (and on 9001, the port the AWS firewall opens) and forwards every `/api/` request to the app on 8081.
- It allows each client IP **5 requests a second**, and at most 5 at the same moment (`burst=4 nodelay`: 1 + 4). Anything over that gets **429 Too Many Requests** with the body `{"error":"Too many requests"}` and never reaches the app. (nginx answers 503 by default; `limit_req_status 429` changes that.)
- nginx does not check tokens. The app does that itself, so requests sent straight to 8081 are just as protected.

On Windows, download nginx from [nginx.org](https://nginx.org/en/download.html), unzip it, copy `nginx.conf` over `conf\nginx.conf`, and from the nginx folder run:

```powershell
start nginx            # start it
.\nginx.exe -t         # check the config after a change
.\nginx.exe -s reload  # apply the change
.\nginx.exe -s quit    # stop it
```

If nginx does not start, another program may already use port 8080 (`netstat -ano | findstr :8080` shows which). Stop that program, or change `listen 8080` to a free port.

To see the limit, send 20 requests at once from Git Bash. About 10 pass and the rest return 429:

```bash
for i in $(seq 1 20); do curl -s -o /dev/null -w "%{http_code}\n" http://localhost:8080/api/tasks & done; wait
```

The requests that pass return 401 because they carry no token. That is expected: the limit counts every request, logged in or not.

Or use [scripts/rate_limit_test.py](scripts/rate_limit_test.py), which needs only Python and prints a count for each status:

```bash
python scripts/rate_limit_test.py                 # 20 requests to http://localhost:8080/api/tasks/1
python scripts/rate_limit_test.py 50              # 50 requests
python scripts/rate_limit_test.py 20 http://localhost:8080/api/tasks/1 <token>
```

```text
Sent 20 requests at once to http://localhost:8080/api/tasks/1
  401: 6  no token (passed nginx)
  429: 14  Too Many Requests (stopped by nginx)
```

## Tests and coverage

The unit tests need no database. The integration tests need an **empty test database** of their own, because they create their tables at the start and drop them at the end. Never point them at a database whose data you want to keep.

Create the test database once, as a MySQL administrator:

```sql
CREATE DATABASE growfin_test;
CREATE USER 'growfin_test'@'localhost' IDENTIFIED BY 'choose_a_test_password';
GRANT ALL PRIVILEGES ON growfin_test.* TO 'growfin_test'@'localhost';
```

Then run from `task-management-api`:

```powershell
.\mvnw.cmd test                                     # unit tests only, no database needed
$env:TEST_DB_PASSWORD = "choose_a_test_password"
.\mvnw.cmd -B clean verify                          # all tests, coverage reports, and the coverage check
```

| Test type | What it checks |
| --- | --- |
| **Unit tests** (`*Test`, run by Surefire) | [Service tests](src/test/java/com/growfin/task_management_api/service) check the business rules with mock repositories. The [controller test](src/test/java/com/growfin/task_management_api/controller/ApiControllerTest.java) checks HTTP behaviour with a mock service. Login and the "own tasks only" rule are tested here too. Exception-handler tests cover server errors that a real database rarely produces. |
| **Integration tests** (`*IT`, run by Failsafe) | [User, task, validation and security tests](src/test/java/com/growfin/task_management_api/integration) send real HTTP requests through Spring and check both the response and what was saved, in a real MySQL or PostgreSQL database. Each request carries a token for the first user the test creates. [SecurityIT](src/test/java/com/growfin/task_management_api/integration/SecurityIT.java) checks login, each kind of bad token (missing, malformed, wrong key, expired, wrong issuer) and the 403 rule. [IdempotencyIT](src/test/java/com/growfin/task_management_api/integration/IdempotencyIT.java) sends the same POST three times and twice at the same moment, and checks that one task is saved. [TaskPagingIT](src/test/java/com/growfin/task_management_api/integration/TaskPagingIT.java) pages through tasks while new ones are created. [EmailJobIT](src/test/java/com/growfin/task_management_api/integration/EmailJobIT.java) drives a job through 5 failures to `DEAD`, retries it, and checks it is sent once. The tests make their own throwaway keys, so `keys/` is not needed. |
| **Coverage** | JaCoCo merges unit and integration results. The build fails if any line or branch of production code is not tested. Nothing is excluded. |

The latest coverage report from the pipeline is online at **https://gideon-sam.github.io/Task-Management-API/** (unit tests only: [/unit/](https://gideon-sam.github.io/Task-Management-API/unit/)). After `clean verify` on your computer, open these files in your browser:

- [target/site/jacoco/index.html](target/site/jacoco/index.html) for combined coverage
- [target/site/jacoco-unit/index.html](target/site/jacoco-unit/index.html) for unit-test coverage only

To run the tests on PostgreSQL instead, point them at an **empty, disposable** PostgreSQL database:

```powershell
$env:TEST_DB_URL = "jdbc:postgresql://localhost:5432/growfin_test"
$env:TEST_DB_USERNAME = "growfin_test"
$env:TEST_DB_PASSWORD = "<test database password>"
.\mvnw.cmd -B clean verify
```

### Mutation testing with PIT

Coverage shows which lines the tests *run*. [PIT](https://pitest.org/) checks whether the tests would *notice* a bug. It changes the service code in small ways, for example removing a call to `setEmail` or turning `>` into `>=`, and reruns the unit tests against each change. A change that makes a test fail is "killed"; one that passes every test "survived" and points to a missing assertion.

```powershell
.\mvnw.cmd test-compile org.pitest:pitest-maven:mutationCoverage "-Djacoco.skip=true"
```

It needs no database and takes a few minutes. Open `target\pit-reports\index.html` for the report. The current result for `UserService`, `TaskService` and `AuthService` is **72 of 72 mutants killed (100%)**, with 100% line coverage. PIT is not part of `verify`, so it never slows down the normal build or CI.

### Load test

The [JMeter load test](jmeter/README.md) creates and reads tasks with 100 virtual users and reports latency percentiles and throughput. Run it against a local or test database only.

### Where to start reading the tests

1. `UserServiceTest.createTrimsTheNameAndLowercasesTheEmail` shows a unit test step by step. `@Mock` creates fake repositories, `when(...).thenReturn(...)` sets their answers, and `verify(...)` checks which calls the service made.
2. `ApiControllerTest` shows how `@MockitoBean` gives a real controller a fake service.
3. `UserApiIT` sends HTTP requests to the real service and database.
4. `TaskBodyValidationIT.createRequiresEachField` starts from one valid task and removes a different field in each row. JUnit runs each row as its own test.

To run one test class: `.\mvnw.cmd "-Dtest=UserServiceTest" test`. In VS Code or IntelliJ you can also click **Run Test** beside a method.

If VS Code underlines code that compiles with `mvnw.cmd clean test-compile`, run **Java: Clean Java Language Server Workspace** from the Command Palette.

## Pipelines

### GitHub Actions

[.github/workflows/ci.yml](../.github/workflows/ci.yml) runs on every push and pull request, and from the **Actions** tab with **Run workflow**.

| Job | What it does |
| --- | --- |
| **Build and test (mysql)** | Runs `clean verify` on a temporary MySQL 8.4 database: all tests plus the 100% coverage check. Uploads the JUnit and JaCoCo reports and the runnable JAR. |
| **Build and test (postgres)** | The same on a temporary PostgreSQL 17 database. |
| **Postman API test (MySQL)** | Creates a fresh MySQL database from [schema.sql](database/mysql/schema.sql), makes a throwaway JWT key pair, starts the tested JAR with the `mysql` profile, and runs every request in the [Postman collection](postman/task_management_api.postman_collection.json) with Newman. Uploads the Newman results and the app log. |
| **CodeQL security scan** | Scans the Java code for security problems. Results appear under the repository's **Security** tab, in **Code scanning**. |
| **Publish coverage report** | On `main` only. Publishes the MySQL job's JaCoCo report to GitHub Pages: https://gideon-sam.github.io/Task-Management-API/ |
| **Deploy to AWS EC2** | On `main` only, after the build, API test and security scan all pass. Sends the JAR to the server, then runs a smoke test on the live API through nginx: it checks that a request without a token gets 401, signs up, logs in, creates a task, completes it, deletes both and checks they are gone. |

Each job starts its own temporary database, so no repository secrets are needed for testing.

The coverage website needs GitHub Pages switched on once: **Settings → Pages → Build and deployment → Source: GitHub Actions**.

If **Publish coverage report** fails with `Multiple artifacts named "github-pages" were unexpectedly found`, the job was re-run inside the same run, which uploads a second copy of the report. Start a fresh run instead: **Actions → Growfin Task API CI → Run workflow** on `main`, or push a new commit.

The deploy job needs three repository secrets (**Settings → Secrets and variables → Actions**):

| Secret | Value |
| --- | --- |
| `EC2_HOST` | The server's Elastic IP |
| `EC2_DEPLOY_KEY` | The private key that the server lets run only `growfin-deploy` |
| `EC2_KNOWN_HOSTS` | The server's SSH host key line, so the runner can check it is talking to the right server |

When a job fails, open the run and expand the failed step to read Maven's error. The API logs the full exception for unexpected errors and returns a short 500 response to the caller.

### Jenkins

The [Jenkinsfile](../Jenkinsfile) runs `clean verify` and keeps the JUnit results, JaCoCo reports and JAR. Use an agent with JDK 17 or later and the Pipeline and JUnit plugins, and give it the `TEST_DB_URL`, `TEST_DB_USERNAME` and `TEST_DB_PASSWORD` environment variables for an empty test database.

### SonarQube

Maven sends JaCoCo's combined report to SonarQube. Start SonarQube, create a project token, then run from `task-management-api`:

```powershell
$env:SONAR_HOST_URL = "http://localhost:9000"
$env:SONAR_TOKEN = "<project token>"
.\mvnw.cmd -B clean verify sonar:sonar "-Dsonar.qualitygate.wait=true"
```

The [SonarQube report](reports/sonarqube.md) records the result for this submission: quality gate passed, 100% coverage, and no bugs, vulnerabilities or code smells.

## AWS server

The live API runs on an EC2 server and uses an Amazon RDS MySQL database that only the server can reach. The [project README](../README.md#aws-setup) describes the resources and security choices.

### Files on the server

| Path | Purpose |
| --- | --- |
| `/opt/growfin/task-management-api.jar` | The running app |
| `/opt/growfin/.env.rds` | Database host, user and password (from [.env.rds.example](.env.rds.example)) |
| `/opt/growfin/rds-truststore.p12` | Amazon's RDS certificates, made by [New-RdsTruststore.ps1](database/mysql/New-RdsTruststore.ps1) |
| `/opt/growfin/keys/` | `jwt-private.pem` and `jwt-public.pem`, the key pair that signs and checks login tokens. Made on the server and readable only by `growfin` |
| `/etc/nginx/nginx.conf` | [nginx.conf](nginx/nginx.conf): serves the API on port 9001 with the rate limit and forwards to the app on 8081 |
| `/etc/systemd/system/growfin-task-api.service` | [growfin-task-api.service](deploy/growfin-task-api.service): runs the JAR with the `rds` profile |
| `/usr/local/bin/growfin-deploy` | [growfin-deploy.sh](deploy/growfin-deploy.sh): swaps the JAR and rolls back if the API does not start |
| `/etc/datadog-agent/conf.d/mysql.d/conf.yaml` | Datadog check, from [datadog-rds.mysql.yaml.example](database/mysql/datadog-rds.mysql.yaml.example) |

### Useful commands

Connect with your own key:

```powershell
ssh -i growfin-key.pem ec2-user@13.238.83.116
```

On the server:

```bash
systemctl status growfin-task-api          # is the API running?
sudo journalctl -u growfin-task-api -f     # follow the API's log
sudo systemctl restart growfin-task-api    # restart the API
sudo nginx -t && sudo systemctl reload nginx   # check and apply an nginx.conf change
sudo datadog-agent status                  # Datadog Agent and MySQL check health
```

To deploy by hand without GitHub Actions, build the JAR and send it to the deploy script:

```powershell
.\mvnw.cmd -B clean verify
ssh -i growfin-key.pem ec2-user@13.238.83.116 /usr/local/bin/growfin-deploy < target\task-management-api-0.0.1-SNAPSHOT.jar
```

### Setting up a new server

1. **RDS.** Create a MySQL 8.4 instance that is not publicly accessible, using a parameter group with `performance_schema = 1`. Connect it to the EC2 instance.
2. **EC2.** On Amazon Linux 2023, install `java-17-amazon-corretto-headless`. Create a `growfin` system user and the `/opt/growfin` folder.
3. **Database.** As the RDS master user, run [schema.sql](database/mysql/schema.sql). Create `growfin_app` with `SELECT, INSERT, UPDATE, DELETE` on `task_management_db` and `REQUIRE SSL`. Create `datadog` with `REQUIRE SSL` and run [datadog-metrics.sql](database/mysql/datadog-metrics.sql).
4. **App.** Copy the JAR, `.env.rds` and `rds-truststore.p12` to `/opt/growfin`, owned by `growfin`. Make the JWT keys in `/opt/growfin/keys` with the `openssl` commands from [Run the API](#run-the-api), owned by `growfin`, with `chmod 600` on the private key. Install the service file, then run `sudo systemctl enable --now growfin-task-api`.
5. **nginx.** Run `sudo dnf install -y nginx`, copy [nginx.conf](nginx/nginx.conf) to `/etc/nginx/nginx.conf`, then `sudo nginx -t` and `sudo systemctl enable --now nginx`. The security group opens only 9001 and 22, so the app's own port 8081 stays private.
6. **Datadog.** Install Agent 7, download the [RDS CA bundle](https://truststore.pki.rds.amazonaws.com/global/global-bundle.pem) to `/etc/datadog-agent/rds-global-bundle.pem`, and install the MySQL check configuration.
7. **Deploys.** Install `growfin-deploy.sh` as `/usr/local/bin/growfin-deploy`. Add the deploy key to `~ec2-user/.ssh/authorized_keys` as `command="/usr/local/bin/growfin-deploy",restrict ssh-ed25519 ...`.

## Design choices

- **Single responsibility.** Controllers handle HTTP. Services hold business rules and transactions. Repositories query the database. Mappers turn entities into API responses.
- **Dependency inversion where it helps tests.** Services receive repository interfaces through their constructors. Spring Data supplies the real implementations, and Mockito supplies fakes in unit tests.
- **Singleton scope.** Spring creates one stateless controller and service of each kind and manages their lifecycle.
- **Stateless security.** Spring Security checks the token on every request. The app keeps no session, so nothing about a user is stored between requests.
- **Builder.** `ResponseEntity.status(...).headers(...).body(...)` builds error responses. MockMvc request builders let a test set parameters, headers and a body step by step.
- **Simple factory methods.** `UserMapper.toResponse` and `TaskMapper.toResponse` build response objects outside the business logic.
- **Task edits in one place.** Create and update both call `Task.updateDetails`. Request validation stays in the request classes, and looking up the assigned user stays in the service.

Adapter and Decorator classes would add layers here without solving a current problem.
