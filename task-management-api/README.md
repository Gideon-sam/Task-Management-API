# Developer guide

This guide covers running the API, its endpoints, the tests, the pipelines, and the AWS server. For an overview and the live link, see the [project README](../README.md).

## Run the API

Install JDK 17 or later. Choose the database you want to use.

| Database | When to use it | How to start it |
| --- | --- | --- |
| **H2** (default) | Local development. No database server needed. | From the outer folder: `.\run.cmd` |
| **PostgreSQL** | Testing against a PostgreSQL server on your computer. | See [PostgreSQL](#postgresql) |
| **MySQL** | Testing against a MySQL server on your computer. | See [MySQL on your computer](#mysql-on-your-computer) |
| **Amazon RDS** | The live server. It runs with the `rds` profile. | See [AWS server](#aws-server) |

The API listens on `http://localhost:9001`. Open `/api/users` to check that it is running.

### H2

```powershell
.\run.cmd
```

`run.cmd` starts the app from the `task-management-api` folder. H2 keeps its data in `task-management-api/data/task_management.mv.db`, so your data survives a restart. You can also run `.\mvnw.cmd spring-boot:run` from `task-management-api`.

### PostgreSQL

1. Create an empty database, for example `task_management_db`.
2. Copy `.env.example` to `.env` in `task-management-api` and enter your connection details.
3. From the outer folder, run:

   ```powershell
   .\run.cmd "-Dspring-boot.run.profiles=postgres"
   ```

This profile lets Hibernate create and update the tables. For an older schema that lacks the task timestamp columns, run [restore-task-timestamps.sql](database/restore-task-timestamps.sql).

### MySQL on your computer

1. Create the database `task_management_db` and a user that can read and write it.
2. Run [database/mysql/schema.sql](database/mysql/schema.sql) in that database to create the tables.
3. Copy `.env.mysql.example` to `.env.mysql` and enter the user's password.
4. From the outer folder, run:

   ```powershell
   .\run.cmd "-Dspring-boot.run.profiles=mysql"
   ```

The `mysql` and `rds` profiles only validate the tables. They never change them, so the schema file is the single source of truth.

Git ignores every `.env` file except the `*.example` templates. Never commit a real password.

## API reference

Send JSON with `Content-Type: application/json` for POST, PUT and PATCH. The [Postman collection](postman/task_management_api.postman_collection.json) has a ready-made request for every row, plus 38 error cases. Set its `baseUrl` variable to `http://localhost:9001`, or to `http://13.238.83.116:9001` for the live server.

| Method and path | What it does |
| --- | --- |
| POST `/api/users` | Creates a user from `name` and `email`. Returns 201 with the user and a `Location` header. |
| GET `/api/users` | Returns all users. |
| GET `/api/users/{id}` | Returns one user, or 404. |
| GET `/api/users/search?email=sam@gmail.com` | Finds a user by email, ignoring upper and lower case. Returns 404 if there is none. |
| PUT `/api/users/{id}` | Replaces the user's name and email. |
| DELETE `/api/users/{id}` | Deletes the user. Returns 409 while the user still has tasks. |
| POST `/api/tasks` | Creates a task from `title`, `dueDate`, `assignedUserId` and `priority`. `description` is optional. `status` defaults to `PENDING`. Returns 201. |
| GET `/api/tasks` | Returns all tasks. The optional filters `status`, `priority`, `userId` and `title` can be combined. `title` matches part of the title, ignoring case. |
| GET `/api/tasks/{id}` | Returns one task, or 404. |
| GET `/api/tasks/status/{status}` | Returns the tasks with that status. |
| GET `/api/tasks/user/{userId}` | Returns the user's tasks, or 404 if the user does not exist. |
| PUT `/api/tasks/{id}` | Replaces every editable field, including `status`. Leaving out `description` clears it. |
| PATCH `/api/tasks/{id}/status` | Changes only the status, for example `{"status":"COMPLETED"}`. |
| DELETE `/api/tasks/{id}` | Deletes the task. |

Rules for input:

- IDs are positive numbers. Dates use `YYYY-MM-DD`.
- `status` is `PENDING`, `IN_PROGRESS` or `COMPLETED`. `priority` is `LOW`, `MEDIUM` or `HIGH`.
- Emails must be Gmail addresses. An email that another user already has returns 409.
- Unknown JSON fields, numbers sent as text, and other invalid input return 400.
- Every error has the same JSON shape: `status`, `error`, `message`, `path` and `timestamp`.

## Tests and coverage

Run from `task-management-api`:

```powershell
.\mvnw.cmd test               # unit tests only
.\mvnw.cmd -B clean verify    # all tests, coverage reports, and the coverage check
```

| Test type | What it checks |
| --- | --- |
| **Unit tests** (`*Test`, run by Surefire) | [Service tests](src/test/java/com/growfin/task_management_api/service) check the business rules with mock repositories. The [controller test](src/test/java/com/growfin/task_management_api/controller/ApiControllerTest.java) checks HTTP behaviour with a mock service. Exception-handler tests cover server errors that a real database rarely produces. |
| **Integration tests** (`*IT`, run by Failsafe) | [User, task and validation tests](src/test/java/com/growfin/task_management_api/integration) send real HTTP requests through Spring and check both the response and what was saved. They use an in-memory H2 database by default. |
| **Coverage** | JaCoCo merges unit and integration results. The build fails if any line or branch of production code is not tested. Nothing is excluded. |

After `clean verify`, open:

- [target/site/jacoco/index.html](target/site/jacoco/index.html) for combined coverage
- [target/site/jacoco-unit/index.html](target/site/jacoco-unit/index.html) for unit-test coverage only

To run the same tests on PostgreSQL or MySQL, point them at an **empty, disposable** database. The tests create and drop their own tables.

```powershell
$env:TEST_DB_URL = "jdbc:postgresql://localhost:5432/growfin_tests"
$env:TEST_DB_USERNAME = "growfin_test"
$env:TEST_DB_PASSWORD = "<test database password>"
.\mvnw.cmd -B clean verify
```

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

1. Three jobs run `clean verify` at the same time, on H2, PostgreSQL 17 and MySQL 8.4. Each job starts its own temporary database, so no repository secrets are needed for testing.
2. Each job uploads its JUnit and JaCoCo reports as an artifact. The H2 job also uploads the runnable JAR.
3. On a push to `main`, after all three jobs pass, the **Deploy to AWS EC2** job sends that JAR to the server and checks that the live API answers.

The deploy job needs three repository secrets (**Settings → Secrets and variables → Actions**):

| Secret | Value |
| --- | --- |
| `EC2_HOST` | The server's Elastic IP |
| `EC2_DEPLOY_KEY` | The private key that the server lets run only `growfin-deploy` |
| `EC2_KNOWN_HOSTS` | The server's SSH host key line, so the runner can check it is talking to the right server |

When a job fails, open the run and expand the failed step to read Maven's error. The API logs the full exception for unexpected errors and returns a short 500 response to the caller.

### Jenkins

The [Jenkinsfile](../Jenkinsfile) runs `clean verify` and keeps the JUnit results, JaCoCo reports and JAR. Use an agent with JDK 17 or later and the Pipeline and JUnit plugins.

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
4. **App.** Copy the JAR, `.env.rds` and `rds-truststore.p12` to `/opt/growfin`, owned by `growfin`. Install the service file, then run `sudo systemctl enable --now growfin-task-api`.
5. **Datadog.** Install Agent 7, download the [RDS CA bundle](https://truststore.pki.rds.amazonaws.com/global/global-bundle.pem) to `/etc/datadog-agent/rds-global-bundle.pem`, and install the MySQL check configuration.
6. **Deploys.** Install `growfin-deploy.sh` as `/usr/local/bin/growfin-deploy`. Add the deploy key to `~ec2-user/.ssh/authorized_keys` as `command="/usr/local/bin/growfin-deploy",restrict ssh-ed25519 ...`.

## Design choices

- **Single responsibility.** Controllers handle HTTP. Services hold business rules and transactions. Repositories query the database. Mappers turn entities into API responses.
- **Dependency inversion where it helps tests.** Services receive repository interfaces through their constructors. Spring Data supplies the real implementations, and Mockito supplies fakes in unit tests.
- **Singleton scope.** Spring creates one stateless controller and service of each kind and manages their lifecycle.
- **Builder.** `ResponseEntity.status(...).headers(...).body(...)` builds error responses. MockMvc request builders let a test set parameters, headers and a body step by step.
- **Simple factory methods.** `UserMapper.toResponse` and `TaskMapper.toResponse` build response objects outside the business logic.
- **Task edits in one place.** Create and update both call `Task.updateDetails`. Request validation stays in the request classes, and looking up the assigned user stays in the service.

Adapter and Decorator classes would add layers here without solving a current problem.
