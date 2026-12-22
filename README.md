# Growfin Task Management API

[![CI/CD](https://github.com/Gideon-sam/Task-Management-API/actions/workflows/ci.yml/badge.svg)](https://github.com/Gideon-sam/Task-Management-API/actions/workflows/ci.yml)
![Java 17](https://img.shields.io/badge/Java-17-orange)
![Spring Boot 3.5](https://img.shields.io/badge/Spring%20Boot-3.5-6DB33F)
![MySQL 8.4](https://img.shields.io/badge/MySQL-8.4-4479A1)
![AWS](https://img.shields.io/badge/AWS-EC2%20%2B%20RDS-FF9900)
![Coverage 100%](https://img.shields.io/badge/coverage-100%25-brightgreen)

A REST API for managing **users** and the **tasks** assigned to them, by **Gideon Samuel**. Mini Project 2 built the API. Mini Project 3 added **login with JSON Web Tokens**, an **nginx** server in front that limits how fast each client can send requests, **safe retries** with an Idempotency-Key, **cursor paging**, and **emails sent in the background** through a job queue in the database.

The API is not just a local project. It is **live on AWS**, keeps its data in **MySQL on Amazon RDS**, is watched by **Datadog**, and is **deployed automatically** every time new code passes all its tests.

| | |
| --- | --- |
| **Live API** | **http://13.238.83.116:9001/api/** (log in first, see [Try it](#try-it-in-one-minute)) |
| **Coverage report** | **https://gideon-sam.github.io/Task-Management-API/** |
| **Built with** | Java 17, Spring Boot 3.5, Spring Data JPA, Hibernate, Spring Security |
| **Security** | Login returns a JWT signed with RS256. Users can change only their own tasks. nginx allows 5 requests a second per client. |
| **Database** | MySQL 8.4 on Amazon RDS. Tests also run on real MySQL and PostgreSQL databases. |
| **Hosting** | AWS EC2 server in Sydney (`ap-southeast-2`) |
| **Reliability** | Retried requests never create a second task. Emails go through a job queue with retries and a dead letter queue, so a broken email provider never slows the API. |
| **Tests** | 230 tests, 100% line and branch coverage |
| **CI/CD** | GitHub Actions runs 5 checks, deploys to AWS, then tests the live API |
| **Monitoring** | Datadog Database Monitoring shows every SQL query |

## Contents

1. [What the API does](#what-the-api-does)
2. [Try it in one minute](#try-it-in-one-minute)
3. [Login and security](#login-and-security)
4. [How the system fits together](#how-the-system-fits-together)
5. [What happens when you create a task](#what-happens-when-you-create-a-task)
6. [Database tables](#database-tables)
7. [CI/CD pipeline](#cicd-pipeline)
8. [Code quality](#code-quality)
9. [AWS setup and security](#aws-setup-and-security)
10. [Monitoring with Datadog](#monitoring-with-datadog)
11. [Run it on your computer](#run-it-on-your-computer)
12. [Project layout](#project-layout)
13. [Glossary](#glossary)

## What the API does

Think of a small team's to-do board:

- A **user** is a person, with a name, a Gmail address and a password.
- A **task** is a piece of work, with a title, an optional description, a due date, a priority (`LOW`, `MEDIUM`, `HIGH`) and a status (`PENDING`, `IN_PROGRESS`, `COMPLETED`).
- Every task is **assigned to one user**. One user can have many tasks.

The API lets you sign up, log in, create, read, update and delete users and tasks, and search tasks by status, priority, user or title. It also protects your data: only logged-in users can use it, only the assigned user can change or delete a task, a user who still has tasks cannot be deleted, and badly formed input gets a clear error.

## Try it in one minute

### In your browser

Open **http://13.238.83.116:9001/api/tasks**. You will see a **401** error as JSON, because you have not logged in. That shows the security is working. Everything else needs Postman or `curl`, which can send a token.

### In Postman

1. Import [the Postman collection](task-management-api/postman/task_management_api.postman_collection.json).
2. Click the collection name, open the **Variables** tab, and set `baseUrl` to `http://13.238.83.116:9001`.
3. Run the requests in this order. Steps 1 and 2 need no token. After step 2, the collection sends the token with every request for you.

| Step | Request | Body (raw JSON) | You should get |
| --- | --- | --- | --- |
| 1 | `POST {{baseUrl}}/api/users` | `{"name":"Gideon Samuel","email":"gideon.demo@gmail.com","password":"Demo-password-1"}` | **201 Created** and the new user's `id` |
| 2 | `POST {{baseUrl}}/api/auth/login` | `{"username":"gideon.demo@gmail.com","password":"Demo-password-1"}` | **200 OK** and an `accessToken` |
| 3 | `POST {{baseUrl}}/api/tasks` | `{"title":"Write report","dueDate":"2027-01-15","assignedUserId":<id from step 1>,"priority":"HIGH"}` | **201 Created**, status `PENDING` |
| 4 | `GET {{baseUrl}}/api/tasks?status=PENDING` | none | **200 OK** and your task |
| 5 | `PATCH {{baseUrl}}/api/tasks/<task id>/status` | `{"status":"COMPLETED"}` | **200 OK** |
| 6 | `DELETE {{baseUrl}}/api/users/<user id>` | none | **409 Conflict**, because the user still has a task |

The token lasts 15 minutes. When requests start returning **401**, send step 2 again.

To send a request by hand, open its **Authorization** tab, choose **Bearer Token**, and paste the `accessToken` from step 2.

Each email can be used only once. If step 1 returns **409 Conflict**, the email is already taken, so change it (for example to `gideon.demo2@gmail.com`) and send it again.

### Endpoints

Base address: **`http://13.238.83.116:9001`**. Every endpoint except sign-up and login needs the header `Authorization: Bearer <accessToken>`.

| Method and path | What it does |
| --- | --- |
| `POST /api/users` | Sign up. No token needed. |
| `POST /api/auth/login` | Log in with email and password. No token needed. Returns the token. |
| `GET /api/users`, `GET /api/users/{id}` | All users, or one user |
| `GET /api/users/search?email=...` | A user found by email |
| `PUT /api/users/{id}`, `DELETE /api/users/{id}` | Change or delete a user. Delete returns **409** if the user still has tasks. |
| `POST /api/tasks` | Create a task and queue an email to the assignee. Send an `Idempotency-Key` header (a UUID) to make retries safe. |
| `GET /api/tasks` | One page of tasks, newest first: `{"items": [...], "nextCursor": "..."}`. `?limit=` (default 20, at most 100), `?after=<nextCursor>` for the next page. Filters: `?status=`, `?priority=`, `?userId=`, `?title=` |
| `GET /api/tasks/{id}` | One task |
| `GET /api/tasks/status/{status}`, `GET /api/tasks/user/{userId}` | Tasks with a status, or tasks of one user |
| `PUT /api/tasks/{id}`, `PATCH /api/tasks/{id}/status`, `DELETE /api/tasks/{id}` | Change or delete a task. Only the assigned user may do this, otherwise **403**. |
| `GET /api/admin/jobs?status=DEAD`, `POST /api/admin/jobs/{id}/retry` | List email jobs (the dead letter queue), and put a dead one back in the queue |

The [developer guide](task-management-api/README.md#api-reference) lists every endpoint and every input rule.

### JaCoCo coverage report

The test coverage report opens in your browser: **https://gideon-sam.github.io/Task-Management-API/**

It lists every class with the share of lines and branches the tests run (100%). Click a class, then a method, to see its source code with each line coloured green when tests run it. The pipeline publishes a fresh report on every push to `main`.

## Login and security

| Rule | How it works |
| --- | --- |
| **Login** | `POST /api/auth/login` checks the email and password. The password is stored only as a BCrypt hash, never as plain text. |
| **Token** | Login returns a JWT signed with **RS256** using a private key. The token holds the user's ID (`sub`), the issuer (`iss`) and an expiry **15 minutes** later. |
| **Checking the token** | Every other request is checked with the public key: the signature, the expiry and the issuer. A missing, invalid or expired token gets **401** with a JSON body. |
| **Own tasks only** | Only the user a task is assigned to can update or delete it. Anyone else gets **403**. |
| **No sessions** | The API is stateless: it keeps no session and sets no cookie. Every request carries its own token. |
| **Open endpoints** | Sign-up, login and the health check (`/actuator/health`) need no token. |
| **Rate limit** | nginx allows each IP address 5 requests a second, plus a small burst. Anything more gets **429** with `{"error":"Too many requests"}`. |

The private key lives only on the server and is never in Git. The [developer guide](task-management-api/README.md#log-in-and-use-the-token) shows how to create the keys and use the token.

## How the system fits together

```mermaid
flowchart LR
    user(["You<br/>browser or Postman"])
    github["GitHub Actions<br/>CI/CD pipeline"]
    datadog["Datadog<br/>Database Monitoring"]

    subgraph aws["AWS cloud · Sydney"]
        subgraph ec2["EC2 server · t3.small"]
            nginx["nginx<br/>port 9001<br/>rate limit"]
            app["Spring Boot API<br/>port 8081<br/>checks the token"]
            agent["Datadog Agent"]
        end
        rds[("Amazon RDS<br/>MySQL 8.4<br/>private")]
    end

    user -->|"HTTP request"| nginx
    nginx -->|"forwards /api/"| app
    app -->|"SQL over encrypted TLS"| rds
    agent -->|"reads query statistics"| rds
    agent -->|"sends metrics"| datadog
    github -->|"deploys the tested JAR"| app
```

| Part | Job |
| --- | --- |
| **nginx** | Receives every request first. Turns away clients that send too many requests, and forwards the rest to the API. |
| **Spring Boot API** | Checks the token, checks the input, applies the business rules, and talks to the database. |
| **Amazon RDS (MySQL)** | Stores users and tasks. Only the EC2 server can reach it. |
| **Datadog Agent** | Runs next to the API and reports every SQL query to Datadog. |
| **GitHub Actions** | Tests every change, then installs it on the server. |

## What happens when you create a task

```mermaid
sequenceDiagram
    autonumber
    actor You as You (Postman)
    participant NG as nginx
    participant API as Spring Boot API
    participant DB as MySQL on RDS
    participant DD as Datadog

    You->>NG: POST /api/tasks with a token and the task
    NG->>NG: Under 5 requests a second from this IP?
    NG->>API: Forward the request
    API->>API: Check the token (signature, expiry, issuer)
    API->>API: Check the JSON (required fields, valid values)
    API->>DB: Find the assigned user by id
    DB-->>API: User found
    API->>DB: One transaction: INSERT the task and its email job (PENDING)
    DB-->>API: New task id
    API-->>You: 201 Created with the task as JSON
    Note over API: About a second later, in the background
    API->>DB: EmailWorker takes up to 10 due email jobs
    API->>API: Send each one to the email provider, then mark it DONE
    DD-->>DB: Every few seconds, read query statistics
    Note over DD: The INSERTs appear in Datadog<br/>with their count and duration
```

The email is never sent during the request, so a slow or broken email provider cannot slow down the API. A failed email is tried again after 2, 4, 8 and 16 seconds. After 5 failures the job is `DEAD`, and an admin can retry it. With an `Idempotency-Key` header, sending the same POST again returns the same task instead of creating a second one.

If something is wrong, the API answers straight away with an error and saves nothing:

| Problem | Answer |
| --- | --- |
| A required field is missing, or a value is invalid | **400 Bad Request** |
| No token, a bad token, an expired token, or a wrong password | **401 Unauthorized** |
| Changing or deleting someone else's task | **403 Forbidden** |
| The assigned user or the task does not exist | **404 Not Found** |
| The email is already used, or the user still has tasks | **409 Conflict** |
| The same `Idempotency-Key` sent with a different body | **422 Unprocessable Entity** |
| More than 5 requests a second from one IP (sent by nginx) | **429 Too Many Requests** |

## Database tables

```mermaid
erDiagram
    USERS ||--o{ TASKS : "is assigned"
    USERS {
        bigint id PK
        varchar name "up to 100 characters"
        varchar email UK "Gmail, unique"
        varchar password_hash "BCrypt hash"
    }
    TASKS {
        bigint id PK
        varchar title "up to 200 characters"
        varchar description "optional"
        date due_date
        enum status "PENDING, IN_PROGRESS, COMPLETED"
        enum priority "LOW, MEDIUM, HIGH"
        bigint assigned_to_id FK "the user's id"
        datetime created_at
        datetime updated_at
    }
    TASKS ||--o| EMAIL_JOBS : "queues"
    EMAIL_JOBS {
        bigint id PK "also the provider's Idempotency-Key"
        bigint task_id
        varchar recipient_email
        enum status "PENDING, DONE, DEAD"
        int attempts "up to 5"
        datetime next_attempt_at
        varchar last_error
    }
    TASKS ||--o| IDEMPOTENCY_KEYS : "created by"
    IDEMPOTENCY_KEYS {
        varchar idempotency_key PK "UUID from the client"
        varchar request_hash "fingerprint of the body"
        bigint task_id
        datetime created_at "expires after 24 hours"
    }
```

The MySQL tables are created by [schema.sql](task-management-api/database/mysql/schema.sql). When the API starts, Hibernate checks that these tables match the Java code, and the API refuses to start if they do not. An older database needs the upgrade scripts run once: [add-user-password.sql](task-management-api/database/mysql/add-user-password.sql) (login) and [add-email-jobs-and-idempotency-keys.sql](task-management-api/database/mysql/add-email-jobs-and-idempotency-keys.sql) (email jobs, idempotency keys and the paging index).

## CI/CD pipeline

**CI** (continuous integration) means every change is built and tested automatically. **CD** (continuous deployment) means every change that passes is put live automatically. Both run in GitHub Actions, defined in [.github/workflows/ci.yml](.github/workflows/ci.yml).

```mermaid
flowchart TD
    push(["git push"]) --> my["1. Test on MySQL 8.4"]
    push --> pg["2. Test on PostgreSQL 17"]
    push --> sec["3. CodeQL security scan"]
    my --> cov["Publish the JaCoCo report<br/>to GitHub Pages"]
    my --> api["4. Postman API test<br/>on the packaged JAR"]
    pg --> api
    api --> gate{"All checks passed,<br/>and the branch is main?"}
    sec --> gate
    gate -- "No" --> stop["Stop. Nothing is deployed."]
    gate -- "Yes" --> deploy["Send the tested JAR to EC2"]
    deploy --> health{"Does the API answer<br/>within 2 minutes?"}
    health -- "No" --> rollback["Restore the previous version<br/>and mark the run as failed"]
    health -- "Yes" --> smoke["5. Smoke test the live API"]
    smoke --> live["New version is live"]
```

| Stage | What it does |
| --- | --- |
| **1. Test on MySQL 8.4** | Builds the app and runs all 230 unit and integration tests on a temporary MySQL database. Saves the runnable JAR. |
| **2. Test on PostgreSQL 17** | Runs the same tests on a temporary PostgreSQL database, to prove the code is not tied to one database. |
| **3. CodeQL security scan** | GitHub's CodeQL reads the Java code and looks for security problems such as SQL injection. Findings appear in the repository's **Security** tab. |
| **4. Postman API test** | Starts the packaged JAR the same way the server does, on a fresh MySQL database built from [schema.sql](task-management-api/database/mysql/schema.sql), and runs all 86 requests of the [Postman collection](task-management-api/postman/task_management_api.postman_collection.json) with Newman, including the login, security, idempotency, paging and email job checks. Every response is checked. |
| **Deploy to AWS EC2** | Only on `main`, and only if all four checks pass. Sends the JAR to the server. |
| **Publish coverage report** | Only on `main`. Publishes the JaCoCo coverage report as a website: **[open the coverage report](https://gideon-sam.github.io/Task-Management-API/)**. |
| **5. Smoke test the live API** | Checks that a request without a token gets 401, then signs up, logs in, creates a task, changes it, deletes the task and the user, and checks they are gone. The live data ends as it started. |

Every database in the pipeline is a real database server, the same kind that runs in production. Nothing uses an in-memory stand-in.
The pipeline also stops if any line or branch of the code is not covered by a test.

Two safety features protect the live server:

- **A key that can only deploy.** GitHub's SSH key can run exactly one script on the server, [growfin-deploy.sh](task-management-api/deploy/growfin-deploy.sh). It cannot open a shell or run anything else.
- **Automatic rollback.** The script keeps the previous version. If the new version does not answer within 2 minutes, it puts the previous version back.

You can watch each run in the repository's **Actions** tab. Each run also keeps its test reports, coverage reports and API test results as downloadable artifacts. A [Jenkinsfile](Jenkinsfile) runs the same build and tests on Jenkins.

## Code quality

![SonarQube project health dashboard: quality gate passed, 0 issues, 1.8% duplication, 100% coverage](task-management-api/reports/sonarqube-dashboard.png)

| Measure | Result |
| --- | --- |
| SonarQube quality gate | Passed (last scan, before login was added) |
| Issues (bugs, vulnerabilities, code smells) | 0 (last scan) |
| Test coverage | 100% of lines and branches |
| Duplicated code | 1.8% (last scan) |
| Tests | 230 passed: 72 unit tests and 158 integration tests |

- **Unit tests** use JUnit 5 and Mockito to test the business rules with fake repositories.
- **Integration tests** send real HTTP requests through Spring to a real database and check what was saved. The security tests try every kind of bad token and check the 401 and 403 rules.
- **JaCoCo** measures coverage. The build fails if a single line or branch is untested.
- **PIT mutation testing** checks that the tests would actually catch bugs. It makes 72 small changes ("mutants") to the service code, such as deleting a line or flipping a condition, and the unit tests catch **all 72 (100%)**. How to run it: [developer guide](task-management-api/README.md#mutation-testing-with-pit).
- **JMeter load test** measures speed under load: logging in, then creating and reading tasks with 100 virtual users. See [jmeter/README.md](task-management-api/jmeter/README.md).

**See the coverage report in your browser:** https://gideon-sam.github.io/Task-Management-API/. It shows every class, with each line coloured green when a test runs it. The pipeline refreshes it on every push to `main`. The unit-test-only report is at [/unit/](https://gideon-sam.github.io/Task-Management-API/unit/).

The full [SonarQube report](task-management-api/reports/sonarqube.md) has the details.

## AWS setup and security

| Resource | Details |
| --- | --- |
| **EC2** `growfin-server` | `t3.small` server running Amazon Linux 2023, Java 17 and nginx, with a fixed Elastic IP `13.238.83.116`. A systemd service starts the API at boot and restarts it if it stops. |
| **RDS** `growfin-mysql` | MySQL 8.4 on `db.t4g.micro`, 20 GB encrypted storage, daily backups. |
| **Parameter group** `growfin-mysql-datadog` | Turns on MySQL's `performance_schema`, which Datadog reads. |
| **Security groups** | Port 9001 on the server is open, and nginx answers there. The API's own port 8081 is closed to the internet, so every request passes nginx's rate limit. The database accepts connections only from the server. |

How the data is kept safe:

- **Only logged-in users get in.** Every request needs a valid token, and users can change only their own tasks.
- **The database is private.** It has no public internet address. Only the EC2 server can reach it.
- **Every connection is encrypted and verified.** The API checks Amazon's certificate and the database's hostname (`sslMode=VERIFY_IDENTITY`).
- **The API has only the rights it needs.** Its MySQL user can read and change rows, but it cannot change or delete tables.
- **No secrets in Git.** Passwords and keys, including the token signing key, are kept in GitHub secrets and in server files that Git ignores.

## Monitoring with Datadog

The Datadog Agent on the EC2 server uses [Database Monitoring](https://docs.datadoghq.com/database_monitoring/) to watch the RDS database. It reads MySQL's `performance_schema`, so it sees **every** query, including ones that finish in under a millisecond. AWS's own Top SQL view samples once per second and misses such fast queries.

To see the API's queries:

1. In Datadog, open **Database Monitoring**, then **Queries**.
2. In the left panel, click the schema **`task_management_db`**.
3. Each row is one kind of query, such as `insert into tasks …`, with how many times it ran and its average duration. Click a row for its graph and full SQL.

Setup files: [datadog-metrics.sql](task-management-api/database/mysql/datadog-metrics.sql) gives the monitoring user read access to the statistics, and [datadog-rds.mysql.yaml.example](task-management-api/database/mysql/datadog-rds.mysql.yaml.example) is the Agent's configuration.

## Run it on your computer

You need **JDK 17 or later**, **MySQL 8** and **Git for Windows** (for `openssl`).

1. Download the code:

   ```powershell
   git clone https://github.com/Gideon-sam/Task-Management-API.git
   cd Task-Management-API
   ```

2. Create the database and its tables. In MySQL, as an administrator:

   ```sql
   CREATE DATABASE task_management_db;
   CREATE USER 'growfin_app'@'localhost' IDENTIFIED BY 'choose_a_password';
   GRANT SELECT, INSERT, UPDATE, DELETE ON task_management_db.* TO 'growfin_app'@'localhost';
   USE task_management_db;
   SOURCE task-management-api/database/mysql/schema.sql;
   ```

3. Copy `task-management-api/.env.mysql.example` to `task-management-api/.env.mysql` and put the same password in `MYSQL_PASSWORD`. Git never commits this file.

4. Create the key pair that signs login tokens. In Git Bash, from `task-management-api`:

   ```bash
   mkdir keys
   openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out keys/jwt-private.pem
   openssl pkey -in keys/jwt-private.pem -pubout -out keys/jwt-public.pem
   ```

   Git never commits the `keys` folder.

5. Start the API (Windows):

   ```powershell
   .\run.cmd
   ```

6. Open http://localhost:8081/actuator/health. It shows `{"status":"UP"}`. Then use Postman with `baseUrl` set to `http://localhost:8081`.

7. Optional: to try the rate limit, run nginx with [nginx/nginx.conf](task-management-api/nginx/nginx.conf) and send requests to port 8080 instead. The [developer guide](task-management-api/README.md#nginx-and-the-rate-limit) has the steps.

The tests need an empty database of their own, because they create and delete their tables. Create one called `growfin_test`, give a user called `growfin_test` all rights on it, then run every test and create the coverage report:

```powershell
cd task-management-api
$env:TEST_DB_PASSWORD = "<growfin_test user's password>"
.\mvnw.cmd -B clean verify
```

Then open `task-management-api/target/site/jacoco/index.html` in your browser. The tests make their own keys, so they do not need step 4.
The [developer guide](task-management-api/README.md) explains how to use PostgreSQL instead, how the tests are organised, and how to manage the AWS server.

## Project layout

```text
.
├── .github/workflows/ci.yml     CI/CD pipeline (tests, API test, security scan, deploy)
├── Jenkinsfile                  Same build and tests on Jenkins
├── run.cmd                      Starts the API on Windows
└── task-management-api/
    ├── src/main/java/...        Controllers, services, repositories, entities, security
    ├── src/test/java/...        Unit and integration tests
    ├── database/mysql/          MySQL tables, upgrade scripts, RDS certificate script, Datadog setup
    ├── deploy/                  Server service file and deploy script
    ├── nginx/                   nginx config: forwards to the API and limits the request rate
    ├── postman/                 Postman collection
    ├── jmeter/                  JMeter load test, run script and result dashboards
    ├── reports/                 SonarQube report and screenshot
    ├── scripts/                 rate_limit_test.py: sends many requests at once to show nginx's 429
    └── README.md                Developer guide
```

Inside `src/main/java/com/growfin/task_management_api`:

| Folder | What it holds |
| --- | --- |
| `controller` | Receives HTTP requests and returns responses |
| `service` | Business rules, such as "a user with tasks cannot be deleted" and "only the assigned user can change a task" |
| `security` | Which endpoints need a token, how tokens are made and checked, and the JSON 401 answer |
| `repository` | Database queries, written with Spring Data JPA |
| `entity` | The `User` and `Task` classes that map to the tables |
| `dto` | The JSON shapes the API accepts and returns |
| `mapper` | Turns entities into response JSON |
| `exception` | Turns errors into clear JSON responses |

## Glossary

| Term | Meaning |
| --- | --- |
| **API** | A way for programs to talk to each other. Here, you send HTTP requests and get JSON back. |
| **REST** | A common style of API that uses URLs for things (`/api/tasks`) and HTTP methods for actions (GET, POST, PUT, PATCH, DELETE). |
| **JSON** | A text format for data, such as `{"name":"Gideon Samuel"}`. |
| **JWT** | JSON Web Token. A signed piece of text that proves who you are. The server signs it at login and checks the signature on every request. |
| **RS256** | A way of signing with two keys: a private key that signs, and a public key that can only check. |
| **BCrypt** | A slow, one-way way of scrambling passwords, so the real password is never stored. |
| **nginx** | A fast web server. Here it sits in front of the API and limits how many requests each client can send. |
| **Rate limit** | A cap on requests per second from one client, so nobody can flood the API. |
| **Idempotency-Key** | A unique ID the client sends with a request. Sending the same request again with the same key has no extra effect. |
| **Cursor paging** | Getting a long list one page at a time, where each page says where the next one starts. |
| **Outbox pattern** | Saving the data and "a message still to send" in the same transaction, then sending the message later. |
| **Exponential backoff** | Waiting longer after each failure (2, 4, 8, 16 seconds), so a struggling service gets time to recover. |
| **Dead letter queue** | The jobs that failed too many times. They wait there for a person to look at them. |
| **Spring Boot** | A Java framework that makes it quick to build web APIs. |
| **JPA / Hibernate** | Libraries that turn Java objects into database rows and back. |
| **EC2** | A virtual server rented from AWS. |
| **RDS** | A database that AWS runs and backs up for you. |
| **Security group** | AWS's firewall. It decides who may connect to which port. |
| **CI/CD** | Automatically testing (CI) and releasing (CD) every change. |
| **Smoke test** | A quick check, right after a release, that the most important actions still work. |
| **CodeQL** | GitHub's tool that scans code for security problems. |
| **Newman** | The command-line runner for Postman collections. |
| **JAR** | The single file that contains the whole built Java application. |
| **Code coverage** | The share of the code that the tests actually run. |
| **Datadog** | A monitoring service that collects metrics from servers and databases. |

## Author

**Gideon Samuel**. Mini Projects 2 and 3, Growfin.
