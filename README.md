# Growfin Task Management API

[![CI/CD](https://github.com/Gideon-sam/Task-Management-API-Mini-project-2-/actions/workflows/ci.yml/badge.svg)](https://github.com/Gideon-sam/Task-Management-API-Mini-project-2-/actions/workflows/ci.yml)
![Java 17](https://img.shields.io/badge/Java-17-orange)
![Spring Boot 3.5](https://img.shields.io/badge/Spring%20Boot-3.5-6DB33F)
![MySQL 8.4](https://img.shields.io/badge/MySQL-8.4-4479A1)
![AWS](https://img.shields.io/badge/AWS-EC2%20%2B%20RDS-FF9900)
![Coverage 100%](https://img.shields.io/badge/coverage-100%25-brightgreen)

A REST API for managing **users** and the **tasks** assigned to them. Mini Project 2 by **Gideon Samuel**.

The API is not just a local project. It is **live on AWS**, keeps its data in **MySQL on Amazon RDS**, is watched by **Datadog**, and is **deployed automatically** every time new code passes all its tests.

| | |
| --- | --- |
| **Live API** | **http://13.238.83.116:9001/api/users** |
| **Coverage report** | **https://gideon-sam.github.io/Task-Management-API-Mini-project-2-/** |
| **Built with** | Java 17, Spring Boot 3.5, Spring Data JPA, Hibernate |
| **Database** | MySQL 8.4 on Amazon RDS. Tests also run on real MySQL and PostgreSQL databases. |
| **Hosting** | AWS EC2 server in Sydney (`ap-southeast-2`) |
| **Tests** | 150 tests, 100% line and branch coverage, SonarQube quality gate passed |
| **CI/CD** | GitHub Actions runs 5 checks, deploys to AWS, then tests the live API |
| **Monitoring** | Datadog Database Monitoring shows every SQL query |

## Contents

1. [What the API does](#what-the-api-does)
2. [Try it in one minute](#try-it-in-one-minute)
3. [How the system fits together](#how-the-system-fits-together)
4. [What happens when you create a task](#what-happens-when-you-create-a-task)
5. [Database tables](#database-tables)
6. [CI/CD pipeline](#cicd-pipeline)
7. [Code quality](#code-quality)
8. [AWS setup and security](#aws-setup-and-security)
9. [Monitoring with Datadog](#monitoring-with-datadog)
10. [Run it on your computer](#run-it-on-your-computer)
11. [Project layout](#project-layout)
12. [Glossary](#glossary)

## What the API does

Think of a small team's to-do board:

- A **user** is a person, with a name and a Gmail address.
- A **task** is a piece of work, with a title, an optional description, a due date, a priority (`LOW`, `MEDIUM`, `HIGH`) and a status (`PENDING`, `IN_PROGRESS`, `COMPLETED`).
- Every task is **assigned to one user**. One user can have many tasks.

The API lets you create, read, update and delete users and tasks, and search tasks by status, priority, user or title. It also protects your data: for example, it will not delete a user who still has tasks, and it rejects badly formed input with a clear error.

## Try it in one minute

### In your browser

Open **http://13.238.83.116:9001/api/users**. You will see the list of users as JSON.

All endpoints start with `/api/`. The plain address `http://13.238.83.116:9001/` has no page, so it shows a 404 error. That is expected.

### Live endpoints

Base address: **`http://13.238.83.116:9001`**

These read-only links open straight in your browser. The ids in them belong to records in the live database at the time of writing; if a record has since been deleted, the link correctly returns 404.

| What you get | Live link |
| --- | --- |
| All users | [/api/users](http://13.238.83.116:9001/api/users) |
| One user by id | [/api/users/2](http://13.238.83.116:9001/api/users/2) |
| A user found by email | [/api/users/search?email=gideon.samuel@gmail.com](http://13.238.83.116:9001/api/users/search?email=gideon.samuel@gmail.com) |
| All tasks | [/api/tasks](http://13.238.83.116:9001/api/tasks) |
| One task by id | [/api/tasks/2](http://13.238.83.116:9001/api/tasks/2) |
| Tasks with a status | [/api/tasks/status/PENDING](http://13.238.83.116:9001/api/tasks/status/PENDING) |
| Tasks of one user | [/api/tasks/user/3](http://13.238.83.116:9001/api/tasks/user/3) |
| Filter by status | [/api/tasks?status=PENDING](http://13.238.83.116:9001/api/tasks?status=PENDING) |
| Filter by priority | [/api/tasks?priority=MEDIUM](http://13.238.83.116:9001/api/tasks?priority=MEDIUM) |
| Search by title | [/api/tasks?title=demo](http://13.238.83.116:9001/api/tasks?title=demo) |
| Combine filters | [/api/tasks?status=PENDING&priority=MEDIUM&userId=3](http://13.238.83.116:9001/api/tasks?status=PENDING&priority=MEDIUM&userId=3) |
| Error example: unknown user | [/api/users/999999](http://13.238.83.116:9001/api/users/999999) returns **404** |
| Error example: invalid status | [/api/tasks?status=DONE](http://13.238.83.116:9001/api/tasks?status=DONE) returns **400** |

These endpoints change data, so send them from Postman (body as raw JSON):

| Method and URL | Body example | Result |
| --- | --- | --- |
| `POST http://13.238.83.116:9001/api/users` | `{"name":"Gideon Samuel","email":"gideon.demo@gmail.com"}` | **201** with the new user |
| `PUT http://13.238.83.116:9001/api/users/{id}` | `{"name":"Gideon Samuel","email":"gideon.demo@gmail.com"}` | **200** with the updated user |
| `DELETE http://13.238.83.116:9001/api/users/{id}` | none | **200**, or **409** if the user still has tasks |
| `POST http://13.238.83.116:9001/api/tasks` | `{"title":"Write report","dueDate":"2027-01-15","assignedUserId":2,"priority":"HIGH"}` | **201** with the new task |
| `PUT http://13.238.83.116:9001/api/tasks/{id}` | `{"title":"Write report","description":"Final draft","dueDate":"2027-01-20","assignedUserId":2,"status":"IN_PROGRESS","priority":"HIGH"}` | **200** with the updated task |
| `PATCH http://13.238.83.116:9001/api/tasks/{id}/status` | `{"status":"COMPLETED"}` | **200** with the new status |
| `DELETE http://13.238.83.116:9001/api/tasks/{id}` | none | **200** |

### JaCoCo coverage report

The test coverage report opens in your browser: **https://gideon-sam.github.io/Task-Management-API-Mini-project-2-/**

It lists every class with the share of lines and branches the tests run (100%). Click a class, then a method, to see its source code with each line coloured green when tests run it. The pipeline publishes a fresh report on every push to `main`.

### In Postman

1. Import [the Postman collection](task-management-api/postman/task_management_api.postman_collection.json).
2. Click the collection name, open the **Variables** tab, and set `baseUrl` to `http://13.238.83.116:9001`.
3. Run the requests in this order:

| Step | Request | Body (raw JSON) | You should get |
| --- | --- | --- | --- |
| 1 | `POST {{baseUrl}}/api/users` | `{"name":"Gideon Samuel","email":"gideon.demo@gmail.com"}` | **201 Created** and the new user's `id` |
| 2 | `POST {{baseUrl}}/api/tasks` | `{"title":"Write report","dueDate":"2027-01-15","assignedUserId":<id from step 1>,"priority":"HIGH"}` | **201 Created**, status `PENDING` |
| 3 | `GET {{baseUrl}}/api/tasks?status=PENDING` | none | **200 OK** and your task |
| 4 | `PATCH {{baseUrl}}/api/tasks/<task id>/status` | `{"status":"COMPLETED"}` | **200 OK** |
| 5 | `DELETE {{baseUrl}}/api/users/<user id>` | none | **409 Conflict**, because the user still has a task |

Each email can be used only once. If step 1 returns **409 Conflict**, the email is already taken, so change it (for example to `gideon.demo2@gmail.com`) and send it again.

The [developer guide](task-management-api/README.md#api-reference) lists every endpoint and every input rule.

## How the system fits together

```mermaid
flowchart LR
    user(["You<br/>browser or Postman"])
    github["GitHub Actions<br/>CI/CD pipeline"]
    datadog["Datadog<br/>Database Monitoring"]

    subgraph aws["AWS cloud · Sydney"]
        subgraph ec2["EC2 server · t3.small"]
            app["Spring Boot API<br/>port 9001"]
            agent["Datadog Agent"]
        end
        rds[("Amazon RDS<br/>MySQL 8.4<br/>private")]
    end

    user -->|"HTTP request"| app
    app -->|"SQL over encrypted TLS"| rds
    agent -->|"reads query statistics"| rds
    agent -->|"sends metrics"| datadog
    github -->|"deploys the tested JAR"| app
```

| Part | Job |
| --- | --- |
| **Spring Boot API** | Receives HTTP requests, checks the input, applies the business rules, and talks to the database. |
| **Amazon RDS (MySQL)** | Stores users and tasks. Only the EC2 server can reach it. |
| **Datadog Agent** | Runs next to the API and reports every SQL query to Datadog. |
| **GitHub Actions** | Tests every change, then installs it on the server. |

## What happens when you create a task

```mermaid
sequenceDiagram
    autonumber
    actor You as You (Postman)
    participant API as Spring Boot API
    participant DB as MySQL on RDS
    participant DD as Datadog

    You->>API: POST /api/tasks with title, dueDate, assignedUserId, priority
    API->>API: Check the JSON (required fields, valid values)
    API->>DB: Find the assigned user by id
    DB-->>API: User found
    API->>DB: INSERT INTO tasks ...
    DB-->>API: New task id
    API-->>You: 201 Created with the task as JSON
    DD-->>DB: Every few seconds, read query statistics
    Note over DD: The INSERT appears in Datadog<br/>with its count and duration
```

If something is wrong, the API answers straight away with an error and saves nothing:

| Problem | Answer |
| --- | --- |
| A required field is missing, or a value is invalid | **400 Bad Request** |
| The assigned user or the task does not exist | **404 Not Found** |
| The email is already used, or the user still has tasks | **409 Conflict** |

## Database tables

```mermaid
erDiagram
    USERS ||--o{ TASKS : "is assigned"
    USERS {
        bigint id PK
        varchar name "up to 100 characters"
        varchar email UK "Gmail, unique"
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
```

The MySQL tables are created by [schema.sql](task-management-api/database/mysql/schema.sql). When the API starts, Hibernate checks that these tables match the Java code, and the API refuses to start if they do not.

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
| **1. Test on MySQL 8.4** | Builds the app and runs all 150 unit and integration tests on a temporary MySQL database. Saves the runnable JAR. |
| **2. Test on PostgreSQL 17** | Runs the same tests on a temporary PostgreSQL database, to prove the code is not tied to one database. |
| **3. CodeQL security scan** | GitHub's CodeQL reads the Java code and looks for security problems such as SQL injection. Findings appear in the repository's **Security** tab. |
| **4. Postman API test** | Starts the packaged JAR the same way the server does, on a fresh MySQL database built from [schema.sql](task-management-api/database/mysql/schema.sql), and runs all 64 requests of the [Postman collection](task-management-api/postman/task_management_api.postman_collection.json) with Newman. Every response is checked. |
| **Deploy to AWS EC2** | Only on `main`, and only if all four checks pass. Sends the JAR to the server. |
| **Publish coverage report** | Only on `main`. Publishes the JaCoCo coverage report as a website: **[open the coverage report](https://gideon-sam.github.io/Task-Management-API-Mini-project-2-/)**. |
| **5. Smoke test the live API** | Creates a user and a task on the live server, changes the task, then deletes both and checks they are gone. The live data ends as it started. |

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
| SonarQube quality gate | Passed |
| Issues (bugs, vulnerabilities, code smells) | 0 |
| Test coverage | 100% of lines and branches |
| Duplicated code | 1.8% |
| Tests | 150 passed: 39 unit tests and 111 integration tests |

- **Unit tests** use JUnit 5 and Mockito to test the business rules with fake repositories.
- **Integration tests** send real HTTP requests through Spring to a real database and check what was saved.
- **JaCoCo** measures coverage. The build fails if a single line or branch is untested.
- **PIT mutation testing** checks that the tests would actually catch bugs. It makes 42 small changes ("mutants") to the service code, such as deleting a line or flipping a condition, and the unit tests catch **all 42 (100%)**. How to run it: [developer guide](task-management-api/README.md#mutation-testing-with-pit).
- **JMeter load test** measures speed under load: creating and reading tasks with 100 virtual users. See [jmeter/README.md](task-management-api/jmeter/README.md).

**See the coverage report in your browser:** https://gideon-sam.github.io/Task-Management-API-Mini-project-2-/. It shows every class, with each line coloured green when a test runs it. The pipeline refreshes it on every push to `main`. The unit-test-only report is at [/unit/](https://gideon-sam.github.io/Task-Management-API-Mini-project-2-/unit/).

The full [SonarQube report](task-management-api/reports/sonarqube.md) has the details.

## AWS setup and security

| Resource | Details |
| --- | --- |
| **EC2** `growfin-server` | `t3.small` server running Amazon Linux 2023 and Java 17, with a fixed Elastic IP `13.238.83.116`. A systemd service starts the API at boot and restarts it if it stops. |
| **RDS** `growfin-mysql` | MySQL 8.4 on `db.t4g.micro`, 20 GB encrypted storage, daily backups. |
| **Parameter group** `growfin-mysql-datadog` | Turns on MySQL's `performance_schema`, which Datadog reads. |
| **Security groups** | Port 9001 on the server is open so anyone can call the API. The database accepts connections only from the server. |

How the data is kept safe:

- **The database is private.** It has no public internet address. Only the EC2 server can reach it.
- **Every connection is encrypted and verified.** The API checks Amazon's certificate and the database's hostname (`sslMode=VERIFY_IDENTITY`).
- **The API has only the rights it needs.** Its MySQL user can read and change rows, but it cannot change or delete tables.
- **No secrets in Git.** Passwords and keys are kept in GitHub secrets and in server files that Git ignores.

## Monitoring with Datadog

The Datadog Agent on the EC2 server uses [Database Monitoring](https://docs.datadoghq.com/database_monitoring/) to watch the RDS database. It reads MySQL's `performance_schema`, so it sees **every** query, including ones that finish in under a millisecond. AWS's own Top SQL view samples once per second and misses such fast queries.

To see the API's queries:

1. In Datadog, open **Database Monitoring**, then **Queries**.
2. In the left panel, click the schema **`task_management_db`**.
3. Each row is one kind of query, such as `insert into tasks …`, with how many times it ran and its average duration. Click a row for its graph and full SQL.

Setup files: [datadog-metrics.sql](task-management-api/database/mysql/datadog-metrics.sql) gives the monitoring user read access to the statistics, and [datadog-rds.mysql.yaml.example](task-management-api/database/mysql/datadog-rds.mysql.yaml.example) is the Agent's configuration.

## Run it on your computer

You need **JDK 17 or later** and **MySQL 8**.

1. Download the code:

   ```powershell
   git clone https://github.com/Gideon-sam/Task-Management-API-Mini-project-2-.git
   cd Task-Management-API-Mini-project-2-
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

4. Start the API (Windows):

   ```powershell
   .\run.cmd
   ```

5. Open http://localhost:9001/api/users.

The tests need an empty database of their own, because they create and delete their tables. Create one called `growfin_test`, give a user called `growfin_test` all rights on it, then run every test and create the coverage report:

```powershell
cd task-management-api
$env:TEST_DB_PASSWORD = "<growfin_test user's password>"
.\mvnw.cmd -B clean verify
```

Then open `task-management-api/target/site/jacoco/index.html` in your browser.
The [developer guide](task-management-api/README.md) explains how to use PostgreSQL instead, how the tests are organised, and how to manage the AWS server.

## Project layout

```text
.
├── .github/workflows/ci.yml     CI/CD pipeline (tests, API test, security scan, deploy)
├── Jenkinsfile                  Same build and tests on Jenkins
├── run.cmd                      Starts the API on Windows
└── task-management-api/
    ├── src/main/java/...        Controllers, services, repositories, entities
    ├── src/test/java/...        Unit and integration tests
    ├── database/mysql/          MySQL tables, RDS certificate script, Datadog setup
    ├── deploy/                  Server service file and deploy script
    ├── postman/                 Postman collection
    ├── jmeter/                  JMeter load test, run script and result dashboards
    ├── reports/                 SonarQube report and screenshot
    └── README.md                Developer guide
```

Inside `src/main/java/com/growfin/task_management_api`:

| Folder | What it holds |
| --- | --- |
| `controller` | Receives HTTP requests and returns responses |
| `service` | Business rules, such as "a user with tasks cannot be deleted" |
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

**Gideon Samuel**. Mini Project 2, Growfin.
