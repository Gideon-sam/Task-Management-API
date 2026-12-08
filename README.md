# Task Management API

[![CI](https://github.com/Gideon-sam/Task-Management-API/actions/workflows/ci.yml/badge.svg)](https://github.com/Gideon-sam/Task-Management-API/actions/workflows/ci.yml)
![Java 17](https://img.shields.io/badge/Java-17-blue)
![Spring Boot 4.2](https://img.shields.io/badge/Spring%20Boot-4.2-6DB33F)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-336791)

A REST API for managing users and the tasks assigned to them, built with Spring Boot and PostgreSQL.

## Contents

- [Features](#features)
- [Architecture](#architecture)
- [Tech stack](#tech-stack)
- [Getting started](#getting-started)
- [Configuration](#configuration)
- [API reference](#api-reference)
- [Error handling](#error-handling)
- [Database](#database)
- [Testing](#testing)
- [Project structure](#project-structure)
- [Design decisions](#design-decisions)
- [Roadmap](#roadmap)

## Features

- Full CRUD for **users** and **tasks** (12 endpoints under `/api/v1`)
- Task search with optional, combinable filters: `status`, `priority`, `userId` and title text
- Request validation with a clear message for every invalid field
- One consistent JSON error format with stable error codes and a request id
- Optimistic locking: updates with an outdated `version` are rejected with `409` instead of overwriting newer data
- Referential integrity: a user who still owns tasks cannot be deleted
- Database schema managed by versioned Flyway migrations
- Interactive API documentation with Swagger UI
- 30 automated tests, a Postman collection with 171 assertions and a JMeter load test

## Architecture

![Architecture](docs/images/architecture.png)

The application follows a layered architecture. Each layer has one responsibility:

| Layer | Package | Responsibility |
|---|---|---|
| Controller | `controller` | HTTP only: maps URLs, validates request bodies (`@Valid`), returns status codes |
| Service | `service` | Business rules and transactions (`@Transactional` on every write) |
| Repository | `repository` | Database access through Spring Data JPA |
| Error handler | `exception` | `@RestControllerAdvice` that turns every exception into the standard error JSON |

Entities never leave the service layer. Controllers receive request DTOs and return response DTOs; `mapper` classes convert between entities and DTOs.

## Tech stack

| Area | Technology |
|---|---|
| Language / runtime | Java 17 |
| Framework | Spring Boot 4.2 (Spring MVC, Spring Data JPA / Hibernate, Bean Validation, Actuator) |
| Database | PostgreSQL, schema migrations with Flyway |
| API documentation | springdoc-openapi (Swagger UI) |
| Tests | JUnit 5, Mockito, MockMvc, AssertJ, JaCoCo coverage |
| API and load testing | Postman / Newman, Apache JMeter 5.6 |
| Build / CI | Maven, GitHub Actions |

## Getting started

### Prerequisites

- JDK 17 or newer
- Maven 3.9 or newer
- PostgreSQL 14 or newer

### 1. Create the database

```sql
CREATE DATABASE taskmanager;
```

The tables are created automatically by Flyway when the application starts.

### 2. Configure the connection

The defaults match a local development setup (`localhost:5434`, user `postgres`). Override them with environment variables if your database is different:

```powershell
# PowerShell
$env:DB_URL = "jdbc:postgresql://localhost:5432/taskmanager"
$env:DB_USERNAME = "postgres"
$env:DB_PASSWORD = "your-password"
```

```bash
# bash
export DB_URL=jdbc:postgresql://localhost:5432/taskmanager
export DB_USERNAME=postgres
export DB_PASSWORD=your-password
```

### 3. Run

```bash
mvn spring-boot:run
```

Or build and run the jar:

```bash
mvn clean package
java -jar target/task-management-api-1.0.0.jar
```

| URL | Purpose |
|---|---|
| http://localhost:8081/swagger-ui.html | Swagger UI |
| http://localhost:8081/v3/api-docs | OpenAPI specification (JSON) |
| http://localhost:8081/actuator/health | Health check, including the database |

## Configuration

All settings live in [`application.yml`](src/main/resources/application.yml) and can be overridden with environment variables.

| Variable | Default | Description |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5434/taskmanager` | JDBC URL of the database |
| `DB_USERNAME` | `postgres` | Database user |
| `DB_PASSWORD` | `123` | Database password (local development default only) |
| `DB_POOL_SIZE` | `10` | Maximum number of pooled database connections |
| `SERVER_PORT` | `8081` | HTTP port |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:3000,http://localhost:5173` | Browser origins allowed to call the API |

## API reference

Base URL: `http://localhost:8081/api/v1`. All request and response bodies are JSON.

### Endpoints

| Method | Path | Description | Success |
|---|---|---|---|
| `POST` | `/users` | Create a user | `201` |
| `GET` | `/users` | List all users | `200` |
| `GET` | `/users/{id}` | Get a user | `200` |
| `PUT` | `/users/{id}` | Replace a user's name and email | `200` |
| `DELETE` | `/users/{id}` | Delete a user (only if they have no tasks) | `204` |
| `GET` | `/users/{id}/tasks?status=` | List the tasks of a user | `200` |
| `POST` | `/tasks` | Create a task | `201` |
| `GET` | `/tasks?status=&priority=&userId=&search=` | Search tasks | `200` |
| `GET` | `/tasks/{id}` | Get a task | `200` |
| `PUT` | `/tasks/{id}` | Replace a task (can reassign it to another user) | `200` |
| `PATCH` | `/tasks/{id}/status` | Change only the status of a task | `200` |
| `DELETE` | `/tasks/{id}` | Delete a task | `204` |

`POST` requests return a `Location` header with the URL of the new resource. Every response carries an `X-Request-Id` header.

### Enumerations

| Field | Values | Default on create |
|---|---|---|
| `status` | `TODO`, `IN_PROGRESS`, `DONE` | `TODO` |
| `priority` | `LOW`, `MEDIUM`, `HIGH` | `MEDIUM` |

### Validation rules

| Request | Rules |
|---|---|
| Create / update user | `name` required, max 100 characters. `email` required, valid format, max 255 characters, unique (case-insensitive). Update also requires `version`. |
| Create task | `title` required, max 200 characters. `description` max 2000 characters. `dueDate` (`yyyy-MM-dd`) cannot be in the past. `userId` required and must exist. |
| Update task (`PUT`) | `title`, `status`, `priority`, `userId` and `version` required. A past `dueDate` is allowed so overdue tasks can still be edited. |
| Change status (`PATCH`) | `status` required. |

### Examples

**Create a user**

```http
POST /api/v1/users
Content-Type: application/json

{ "name": "Gideon Samuel", "email": "gideon@example.com" }
```

```http
HTTP/1.1 201 Created
Location: /api/v1/users/1

{
  "id": 1,
  "name": "Gideon Samuel",
  "email": "gideon@example.com",
  "version": 0,
  "createdAt": "2026-12-08T10:15:30.123Z",
  "updatedAt": "2026-12-08T10:15:30.123Z"
}
```

**Create a task**

```http
POST /api/v1/tasks
Content-Type: application/json

{
  "title": "Prepare sprint demo",
  "description": "Slides and a live walkthrough of the API",
  "priority": "HIGH",
  "dueDate": "2026-12-31",
  "userId": 1
}
```

```http
HTTP/1.1 201 Created
Location: /api/v1/tasks/1

{
  "id": 1,
  "title": "Prepare sprint demo",
  "description": "Slides and a live walkthrough of the API",
  "status": "TODO",
  "priority": "HIGH",
  "dueDate": "2026-12-31",
  "user": { "id": 1, "name": "Gideon Samuel" },
  "version": 0,
  "createdAt": "2026-12-08T10:16:02.456Z",
  "updatedAt": "2026-12-08T10:16:02.456Z"
}
```

**Update a task** — send the `version` from your last read. If someone else changed the task in the meantime, the API returns `409 VERSION_CONFLICT`.

```http
PUT /api/v1/tasks/1
Content-Type: application/json

{
  "title": "Prepare sprint demo",
  "status": "IN_PROGRESS",
  "priority": "HIGH",
  "dueDate": "2026-12-31",
  "userId": 1,
  "version": 0
}
```

**Change only the status**

```http
PATCH /api/v1/tasks/1/status
Content-Type: application/json

{ "status": "DONE" }
```

**Search tasks** — every filter is optional and filters can be combined. `search` matches part of the title, ignoring case. Results are ordered by id.

```http
GET /api/v1/tasks?status=TODO&priority=HIGH&userId=1&search=demo
```

## Error handling

Every error has the same shape:

```json
{
  "timestamp": "2026-12-08T10:20:00.789Z",
  "status": 400,
  "error": "Bad Request",
  "errorCode": "VALIDATION_FAILED",
  "message": "Request has 2 invalid field(s)",
  "path": "/api/v1/users",
  "requestId": "3b1d9c2a-6f0e-4c55-9a8e-2f1c7d4b8e10",
  "fieldErrors": [
    { "field": "name", "message": "name is required" },
    { "field": "email", "message": "email must be a valid email address" }
  ]
}
```

`fieldErrors` is only present for validation errors. `requestId` matches the `X-Request-Id` response header and appears in every log line of the request, so a reported error can be traced in the logs. Stack traces are never returned to clients.

| Status | `errorCode` | When | Example message |
|---|---|---|---|
| 400 | `VALIDATION_FAILED` | A body field breaks a validation rule | `Request has 2 invalid field(s)` |
| 400 | `MALFORMED_REQUEST` | The body is not valid JSON or contains an unknown value | `Invalid value 'FINISHED'. Allowed values: [TODO, IN_PROGRESS, DONE]` |
| 400 | `INVALID_PARAMETER` | A path or query parameter has the wrong type | `Invalid value 'abc' for parameter 'id'` |
| 404 | `RESOURCE_NOT_FOUND` | The user or task does not exist | `Task with id 99 was not found` |
| 404 | `ENDPOINT_NOT_FOUND` | The URL does not exist | `No endpoint GET /api/v1/projects` |
| 405 | `METHOD_NOT_ALLOWED` | The HTTP method is not supported on that URL | `Method PATCH is not allowed here. Allowed: [POST, GET]` |
| 415 | `UNSUPPORTED_MEDIA_TYPE` | The body is not sent as JSON | `Content-Type 'text/plain;charset=UTF-8' is not supported. Use 'application/json'` |
| 409 | `DUPLICATE_RESOURCE` | The email is already used | `A user with email 'gideon@example.com' already exists` |
| 409 | `VERSION_CONFLICT` | The client sent an outdated `version` | `Task with id 1 was changed by someone else (you sent version 0, current version is 1). Get it again and retry.` |
| 409 | `RESOURCE_IN_USE` | Deleting a user who still has tasks | `User with id 1 still has tasks. Delete or reassign them first.` |
| 409 | `DATA_INTEGRITY_VIOLATION` | A database constraint rejected the change | `The request conflicts with existing data` |
| 503 | `SERVICE_UNAVAILABLE` | The database cannot be reached | `The service is temporarily unavailable. Please retry in a few seconds.` |
| 500 | `INTERNAL_ERROR` | An unexpected error (logged with its stack trace) | `An unexpected error occurred. Quote the requestId when reporting this problem.` |

## Database

```mermaid
erDiagram
    USERS ||--o{ TASKS : "owns"
    USERS {
        bigint id PK
        varchar name "max 100, not blank"
        varchar email UK "max 255, stored in lower case"
        bigint version "optimistic locking"
        timestamptz created_at
        timestamptz updated_at
    }
    TASKS {
        bigint id PK
        varchar title "max 200, not blank"
        varchar description "max 2000"
        varchar status "TODO, IN_PROGRESS, DONE"
        varchar priority "LOW, MEDIUM, HIGH"
        date due_date
        bigint user_id FK "ON DELETE RESTRICT"
        bigint version "optimistic locking"
        timestamptz created_at
        timestamptz updated_at
    }
```

The schema is defined in [`V1__create_users_and_tasks.sql`](src/main/resources/db/migration/V1__create_users_and_tasks.sql) and applied by Flyway. Hibernate runs with `ddl-auto: validate`, so the application refuses to start if the entities and the tables do not match.

| Rule | Implementation |
|---|---|
| A task always belongs to a user | `user_id NOT NULL` with a foreign key to `users` |
| A user with tasks cannot be deleted | Foreign key `ON DELETE RESTRICT` (the API checks first and returns `409`) |
| Emails are unique | `UNIQUE (email)`; emails are stored in lower case |
| Only known status and priority values | `CHECK` constraints matching the Java enums |
| No blank names or titles | `CHECK (length(trim(...)) > 0)` |
| Optimistic locking | `version` column, managed by JPA `@Version` |

| Index | Used by |
|---|---|
| `idx_tasks_user_id_status (user_id, status)` | Filtering by user (with or without status) and the "user still has tasks" check |
| `idx_tasks_status (status)` | Filtering by status alone |

## Testing

### Unit and controller tests

```bash
mvn test      # 30 tests, no database required
mvn verify    # tests + coverage report in target/site/jacoco/index.html
```

| Test class | Type | Tests |
|---|---|---|
| `UserServiceTest`, `TaskServiceTest` | Service unit tests with Mockito | 17 |
| `UserControllerTest`, `TaskControllerTest` | `@WebMvcTest` with MockMvc: routing, validation, error responses, CORS | 13 |

### Postman collection

[`postman/Task-Management-API.postman_collection.json`](postman/Task-Management-API.postman_collection.json) covers every endpoint and every error status: **46 requests and 171 assertions**. It creates its own data and deletes it at the end, so it can be run repeatedly.

| Folder | Contents |
|---|---|
| 1. Users | Create, get, list and update users |
| 2. Tasks | Create, get, update, change status and reassign tasks |
| 3. Search & Filter | Filters by status, user, priority and title, alone and combined |
| 4. Error Handling | One request per error case: 400, 404, 405, 415 and 409 |
| 5. Delete & Cleanup | Removes the data created by the run |
| 6. Health & API Docs | Health check and OpenAPI specification |

Import it into Postman and click **Run**, or run it from the command line with Newman:

```bash
npx newman run postman/Task-Management-API.postman_collection.json
```

### Load test

The [`jmeter`](jmeter) folder contains a JMeter test plan, a runner script and the measured results. Summary (API and PostgreSQL on one laptop, 0 errors in every run):

| Scenario | Requests | Throughput | Average | p95 | p99 |
|---|---|---|---|---|---|
| 100 users joining over 10 s | 1,000 | 100 req/s (set by the test pace) | 4 ms | 7 ms | 11 ms |
| 100 users at the same time | 4,000 | 502 req/s | 145 ms | 748 ms | 1,506 ms |

See [jmeter/README.md](jmeter/README.md) for the full results and how to run them.

## Project structure

```
├── .github/workflows/ci.yml          Build and test on every push and pull request
├── docs/images/                      Architecture diagram
├── jmeter/                           Load test plan, runner script and results
├── postman/                          Postman collection
├── src/main/java/com/growfin/taskapi
│   ├── config/                       CORS and OpenAPI configuration
│   ├── controller/                   REST controllers
│   ├── dto/request/                  Request bodies with validation rules
│   ├── dto/response/                 Response bodies
│   ├── entity/                       JPA entities and enums
│   ├── exception/                    Custom exceptions, error format, global handler
│   ├── filter/                       Request id filter
│   ├── mapper/                       Entity to DTO conversion
│   ├── repository/                   Spring Data JPA repositories
│   └── service/                      Business logic
├── src/main/resources
│   ├── application.yml               Configuration
│   └── db/migration/                 Flyway migrations
└── src/test/java/com/growfin/taskapi Unit and controller tests
```

## Design decisions

- **DTOs instead of entities in the API.** The API contract stays stable when the tables change, clients cannot set fields such as `id` or `version`, and lazy-loading problems cannot reach the JSON layer.
- **Optimistic locking.** Each update must carry the `version` the client last read. The service compares it explicitly, and JPA `@Version` catches the rare case of two updates at the same moment. No database locks are held between requests.
- **No N+1 queries.** Task queries use `JOIN FETCH t.user`, so a list of tasks and their users is loaded in a single SQL query. `open-in-view` is disabled so no queries run outside the service layer.
- **Database constraints as a safety net.** The service checks business rules first to return clear messages; unique, foreign-key and check constraints still protect the data if two requests race.
- **Restrict instead of cascade.** Deleting a user never silently deletes their tasks; the client must delete or reassign them first.
- **Unchecked custom exceptions.** Services throw small `RuntimeException` subclasses; `@Transactional` rolls back automatically and a single `@RestControllerAdvice` maps each one to a status code.
- **Configuration through environment variables.** The same jar runs locally, in a container or on a server without code changes.
- **API versioning in the path.** All endpoints live under `/api/v1`, so a future incompatible version can be added alongside.

## Roadmap

- Pagination for list endpoints (`page` and `size` parameters)
- Authentication and authorisation with Spring Security and JWT
- Integration tests against a real PostgreSQL instance with Testcontainers
- Docker image and `docker-compose.yml` for one-command setup
