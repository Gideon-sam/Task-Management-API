# Task Management API — Version 1

A REST API for managing **users** and their **tasks**, built with **Spring Boot 4.2**, **Java 17** and **PostgreSQL**.
Submission for *Mini Project 1* of the intern training programme.

| | |
|---|---|
| **Base URL** | `http://localhost:8081/api/v1` |
| **Swagger UI** | http://localhost:8081/swagger-ui.html |
| **Health check** | http://localhost:8081/actuator/health |
| **Postman collection** | [`postman/Task-API-v1.postman_collection.json`](postman/Task-API-v1.postman_collection.json) — 48 requests, 180 automatic checks |

## Contents

1. [Features](#1-features)
2. [Getting started](#2-getting-started)
3. [Testing](#3-testing)
4. [API reference](#4-api-reference)
5. [Error handling](#5-error-handling)
6. [Architecture](#6-architecture)
7. [Database design](#7-database-design)
8. [Project structure](#8-project-structure)
9. [Design decisions](#9-design-decisions)

---

## 1. Features

- **Full CRUD** for users and tasks — 12 REST endpoints.
- **Many-to-one relationship**: every task belongs to exactly one user; tasks can be reassigned.
- **Search** tasks by status, priority, user and title text, with **pagination** and **sorting**.
- **Validation** of every request, with every invalid field reported at once.
- **One consistent error format** for every error, with the correct HTTP status code (400, 404, 405, 409, 415, 500, 503).
- **Optimistic locking**: two people can't silently overwrite each other's changes.
- **Database migrations** with Flyway; constraints and indexes defined in SQL.
- **Documentation**: this README, interactive Swagger UI, and a self-testing Postman collection.

| Technology | Used for |
|---|---|
| Spring Boot 4.2 (Web MVC, Validation, Actuator) | REST API, input validation, health check |
| Spring Data JPA + Hibernate 7 | Database access |
| PostgreSQL | Database |
| Flyway | Creating and versioning the database schema |
| springdoc-openapi | Swagger UI |
| JUnit 5 + Mockito | Automated tests |

---

## 2. Getting started

### Prerequisites

- Java 17 or newer
- Maven 3.9 or newer
- PostgreSQL running locally

### Step 1 — Create the database (once)

```sql
CREATE DATABASE taskmanager_v1;
```

### Step 2 — Start the API

```powershell
cd v1-task-api
mvn spring-boot:run
```

Wait for the line `Started TaskApiApplication`. On the first start, **Flyway** creates the tables automatically from
[`V1__create_users_and_tasks.sql`](src/main/resources/db/migration/V1__create_users_and_tasks.sql).

### Step 3 — Check that it is running

Open http://localhost:8081/actuator/health. The response should be `{"status":"UP", ...}`.

### Configuration

All settings have defaults for a local machine and can be overridden with environment variables, without changing any code.

| Variable | Default | Meaning |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5434/taskmanager_v1` | Database connection |
| `DB_USERNAME` | `postgres` | Database user |
| `DB_PASSWORD` | `123` | Database password (local development only) |
| `SERVER_PORT` | `8081` | Port of the API |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:3000,http://localhost:5173` | Browser apps (e.g. the React UI) allowed to call the API |

Example:

```powershell
$env:DB_URL="jdbc:postgresql://localhost:5432/taskmanager_v1"; $env:DB_PASSWORD="secret"; mvn spring-boot:run
```

---

## 3. Testing

### Postman (recommended)

1. In Postman, click **Import** and select [`postman/Task-API-v1.postman_collection.json`](postman/Task-API-v1.postman_collection.json).
2. Click the collection, then **Run**. All **48 requests** run in order and **180 checks** should pass.

You can also send the requests one by one from the top. Ids and versions from each response are stored automatically and used by the next request. Every request has a description of what it demonstrates and the expected status code.

| Folder | What it covers |
|---|---|
| 1. Users | Create (first request: *Gideon Samuel*), get, list, update |
| 2. Tasks | Create, get, update (PUT), change status (PATCH), reassign to another user |
| 3. Search & Filter | Filter by status, user, priority and title; pagination, sorting, maximum page size |
| 4. Error Handling | One sub-folder per status code: 400, 404, 405 / 415, 409 |
| 5. Delete & Cleanup | Deletes everything the run created, so it can be run again |
| 6. Health & API Docs | Health check and the OpenAPI specification |

After every request the collection also checks that the response has an `X-Request-Id` header, and that every error uses the standard error format.

### Swagger UI

Open http://localhost:8081/swagger-ui.html, choose an endpoint, click **Try it out**, then **Execute**.

### Automated tests

```powershell
mvn test
```

30 tests run in a few seconds and need **no database**: the repositories are replaced by mocks.

| Test class | What it checks |
|---|---|
| `UserServiceTest`, `TaskServiceTest` | Business rules: defaults, duplicate email, version conflict, reassigning, delete rules |
| `UserControllerTest`, `TaskControllerTest` | HTTP layer: status codes, validation errors, error format, CORS |

---

## 4. API reference

### Endpoints

| # | Method | Path | Description | Success | Possible errors |
|---|---|---|---|---|---|
| 1 | `POST` | `/api/v1/users` | Create a user | `201` + `Location` | 400, 409 email used |
| 2 | `GET` | `/api/v1/users` | List users (paginated) | `200` | 400 bad sort field |
| 3 | `GET` | `/api/v1/users/{id}` | Get one user | `200` | 404 |
| 4 | `PUT` | `/api/v1/users/{id}` | Update a user | `200` | 400, 404, 409 |
| 5 | `DELETE` | `/api/v1/users/{id}` | Delete a user | `204` | 404, 409 user has tasks |
| 6 | `GET` | `/api/v1/users/{id}/tasks` | Tasks of one user | `200` | 400 bad filter, 404 user not found |
| 7 | `POST` | `/api/v1/tasks` | Create a task | `201` + `Location` | 400, 404 user not found |
| 8 | `GET` | `/api/v1/tasks` | Search tasks (paginated) | `200` | 400 bad filter or sort |
| 9 | `GET` | `/api/v1/tasks/{id}` | Get one task | `200` | 404 |
| 10 | `PUT` | `/api/v1/tasks/{id}` | Update (or reassign) a task | `200` | 400, 404, 409 |
| 11 | `PATCH` | `/api/v1/tasks/{id}/status` | Change only the status | `200` | 400, 404 |
| 12 | `DELETE` | `/api/v1/tasks/{id}` | Delete a task | `204` | 404 |

A non-numeric id such as `/api/v1/tasks/abc` returns `400`.

### Search, pagination and sorting

All parameters are optional and can be combined.

| Parameter | Example | Meaning |
|---|---|---|
| `status` | `TODO` | `TODO`, `IN_PROGRESS` or `DONE` |
| `priority` | `HIGH` | `LOW`, `MEDIUM` or `HIGH` |
| `userId` | `3` | Tasks assigned to this user |
| `search` | `demo` | Title contains this text (upper/lower case ignored) |
| `page` | `0` | Page number, starting at 0 |
| `size` | `20` | Items per page (default 20, maximum 100) |
| `sort` | `dueDate,asc` | Sort field and direction |

Example: `GET /api/v1/tasks?status=TODO&userId=3&search=demo&sort=dueDate,asc` returns user 3's TODO tasks whose title contains "demo", earliest due date first.

Sortable fields — users: `id`, `name`, `email`, `createdAt`, `updatedAt`; tasks: `id`, `title`, `status`, `dueDate`, `createdAt`, `updatedAt`.

### Request bodies

| Body | Fields |
|---|---|
| Create user | `name` (required, max 100), `email` (required, valid email, max 255) |
| Update user | `name`, `email`, `version` (all required) |
| Create task | `title` (required, max 200), `description` (max 2000), `status` (default `TODO`), `priority` (default `MEDIUM`), `dueDate` (`yyyy-MM-dd`, not in the past), `userId` (required) |
| Update task | `title`, `status`, `priority`, `userId`, `version` (required); `description`, `dueDate` (optional) |
| Change status | `status` (required) |

`version` is the value from the last GET. It protects against overwriting someone else's change (see [Design decisions](#9-design-decisions)).

### Example — create a task

Request:

```http
POST /api/v1/tasks
Content-Type: application/json

{
  "title": "Prepare sprint demo",
  "priority": "HIGH",
  "dueDate": "2026-12-31",
  "userId": 1
}
```

Response:

```http
HTTP/1.1 201 Created
Location: /api/v1/tasks/7

{
  "id": 7,
  "title": "Prepare sprint demo",
  "description": null,
  "status": "TODO",
  "priority": "HIGH",
  "dueDate": "2026-12-31",
  "user": { "id": 1, "name": "Gideon Samuel" },
  "version": 0,
  "createdAt": "2026-12-08T10:15:30Z",
  "updatedAt": "2026-12-08T10:15:30Z"
}
```

Paginated responses have this shape:

```json
{ "content": [ ... ], "page": 0, "size": 20, "totalElements": 42, "totalPages": 3, "first": true, "last": false }
```

---

## 5. Error handling

Every error has the **same JSON format**, so a client needs only one piece of error-handling code:

```json
{
  "timestamp": "2026-12-08T10:15:30Z",
  "status": 400,
  "error": "Bad Request",
  "errorCode": "VALIDATION_FAILED",
  "message": "Request has 2 invalid field(s)",
  "path": "/api/v1/users",
  "requestId": "4377d394-c1ca-462c-9e14-fdd8eb0f5635",
  "fieldErrors": [
    { "field": "email", "message": "email must be a valid email address" },
    { "field": "name",  "message": "name is required" }
  ]
}
```

| Status | `errorCode` | When it happens |
|---|---|---|
| 400 | `VALIDATION_FAILED` | A body field breaks a rule (blank title, invalid email, due date in the past) |
| 400 | `MALFORMED_REQUEST` | The body is not valid JSON, or has an unknown value such as `"status": "FINISHED"` |
| 400 | `INVALID_PARAMETER` | A wrong value in the URL: `/tasks/abc`, `?status=FINISHED`, `?sort=password` |
| 404 | `RESOURCE_NOT_FOUND` | The user or task id does not exist |
| 404 | `ENDPOINT_NOT_FOUND` | The URL does not exist |
| 405 | `METHOD_NOT_ALLOWED` | The HTTP method is not supported on this URL (e.g. `PATCH /users`) |
| 409 | `DUPLICATE_RESOURCE` | The email is already used by another user |
| 409 | `VERSION_CONFLICT` | Someone else changed the record after you read it |
| 409 | `RESOURCE_IN_USE` | Deleting a user who still has tasks |
| 409 | `DATA_INTEGRITY_VIOLATION` | A database rule blocked the change |
| 415 | `UNSUPPORTED_MEDIA_TYPE` | The body is not sent as `application/json` |
| 500 | `INTERNAL_ERROR` | An unexpected error. Details go to the server log only, never to the client |
| 503 | `SERVICE_UNAVAILABLE` | The database cannot be reached. Try again later |

**How it works:** services throw a small exception such as `ResourceNotFoundException`. The
[`GlobalExceptionHandler`](src/main/java/com/growfin/taskapi/exception/GlobalExceptionHandler.java) catches it and
returns the matching status code and error body. Controllers and services never build error responses themselves.

**Request id:** every response carries an `X-Request-Id` header. The same id appears in the error body and in every log
line of that request, so a reported error can be found in the logs immediately.

---

## 6. Architecture

The application uses a classic **layered architecture**. Each layer has one job and only talks to the layer below it.

```mermaid
flowchart LR
    C[Client<br/>Postman / React] -->|JSON| CT[Controller<br/>HTTP only]
    CT --> S[Service<br/>business rules]
    S --> R[Repository<br/>database access]
    R --> DB[(PostgreSQL)]
    S -. throws exception .-> H[GlobalExceptionHandler<br/>error response]
```

| Layer | Responsibility | Example |
|---|---|---|
| **Controller** | Receive the HTTP request, validate the body (`@Valid`), return the status code | `TaskController` |
| **Service** | Business rules and transactions | `TaskService` — default status, version check |
| **Repository** | Read and write the database (Spring Data JPA) | `TaskRepository` |
| **DTO** | What the API receives and returns — never the database entities | `CreateTaskRequest`, `TaskResponse` |
| **Mapper** | Converts an entity into a response DTO | `TaskMapper` |

### One request step by step: `POST /api/v1/tasks`

1. **`RequestIdFilter`** gives the request an id for the logs and the `X-Request-Id` header.
2. **`TaskController.createTask`** — Spring converts the JSON into a `CreateTaskRequest`; `@Valid` checks the rules (title required, due date not in the past, ...). If a rule fails → **400**.
3. **`TaskService.createTask`** — loads the user (missing → **404**), applies the defaults `TODO` / `MEDIUM`, and saves the task inside a transaction.
4. **`TaskRepository.save`** — Spring Data runs the SQL `INSERT`.
5. **`TaskMapper.toResponse`** — converts the saved entity into a `TaskResponse`.
6. **`TaskController`** returns **201 Created** with a `Location` header pointing to the new task.

---

## 7. Database design

```mermaid
erDiagram
    USERS ||--o{ TASKS : "owns"
    USERS {
        bigint id PK
        varchar name "NOT NULL"
        varchar email "NOT NULL, UNIQUE"
        bigint version "optimistic lock"
        timestamptz created_at
        timestamptz updated_at
    }
    TASKS {
        bigint id PK
        varchar title "NOT NULL"
        varchar description
        varchar status "CHECK: TODO / IN_PROGRESS / DONE"
        varchar priority "CHECK: LOW / MEDIUM / HIGH"
        date due_date
        bigint user_id FK "NOT NULL, ON DELETE RESTRICT"
        bigint version "optimistic lock"
        timestamptz created_at
        timestamptz updated_at
    }
```

One user owns many tasks; each task belongs to exactly one user.

| Rule | How the database enforces it |
|---|---|
| Every task has an owner | `user_id NOT NULL` with a foreign key to `users` |
| A user with tasks can't be deleted | `ON DELETE RESTRICT` (the API checks first and returns a clear 409) |
| No two users share an email | `UNIQUE (email)`; emails are stored in lower case, so `A@x.com` equals `a@x.com` |
| Only known statuses and priorities | `CHECK` constraints that match the Java enums |
| Fast filtering | Index `(user_id, status)` for a user's tasks; index `(status)` for filtering by status |

The schema is created by **Flyway** from versioned SQL files. Hibernate only *validates* that the Java entities match the tables (`ddl-auto: validate`).

---

## 8. Project structure

```
v1-task-api/
├── pom.xml                              dependencies and build
├── postman/                             Postman collection
└── src/
    ├── main/java/com/growfin/taskapi/
    │   ├── TaskApiApplication.java      entry point
    │   ├── controller/                  HTTP endpoints
    │   │   ├── UserController.java
    │   │   └── TaskController.java
    │   ├── service/                     business rules and transactions
    │   │   ├── UserService.java
    │   │   ├── TaskService.java
    │   │   └── SortValidator.java       allowed sort fields
    │   ├── repository/                  database access
    │   │   ├── UserRepository.java
    │   │   └── TaskRepository.java      search query (JOIN FETCH, no N+1)
    │   ├── entity/                      tables as Java classes
    │   │   ├── User.java, Task.java
    │   │   └── TaskStatus.java, TaskPriority.java
    │   ├── dto/
    │   │   ├── request/                 what clients send (with validation rules)
    │   │   └── response/                what clients receive
    │   ├── mapper/                      entity → response DTO
    │   ├── exception/                   custom exceptions + GlobalExceptionHandler
    │   ├── filter/RequestIdFilter.java  request id for logs
    │   └── config/                      Swagger and CORS settings
    ├── main/resources/
    │   ├── application.yml              configuration
    │   └── db/migration/                Flyway SQL files
    └── test/java/                       automated tests
```

---

## 9. Design decisions

| Decision | Reason |
|---|---|
| **DTOs instead of entities in the API** | The API stays stable when the database changes; clients can't set fields like `id` or `version`; no lazy-loading or endless-JSON problems. |
| **Validation on DTOs + one global exception handler** | Bad input is rejected before any business code runs, and every error has the same format and the right status code. |
| **Optimistic locking (`version`)** | If two people edit the same record, the second gets `409` instead of silently overwriting the first. No database locks are held. |
| **`JOIN FETCH` in task queries** | A page of 20 tasks with their user names needs 1 query, not 21 (avoids the N+1 problem). |
| **Pagination everywhere, maximum 100 per page** | No request can load an entire table into memory. |
| **Sort allow-list** | `?sort=password` returns a clear `400` instead of a database error. |
| **`@Transactional` on every method that changes data** | Create, update and delete are all-or-nothing: if anything fails, nothing is saved. |
| **Delete user with tasks → `409`, not cascade** | Deleting a user must never silently delete their work. |
| **Flyway + `ddl-auto: validate`** | The schema is versioned SQL that can be reviewed; the app refuses to start if code and tables disagree. |
| **CORS limited to known origins** | The React UI can call the API from the browser; unknown websites cannot. |
| **Configuration from environment variables** | The same build runs on any machine; several copies can run behind a load balancer (see Version 2). |
