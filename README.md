# Task Management API: Version 1

A REST API for **users** and their **tasks**, built with Spring Boot 4.2, Java 17 and PostgreSQL.
This is the Mini Project 1 submission.

| What | Where |
|---|---|
| API base URL | `http://localhost:8081/api/v1` |
| Swagger UI (try every endpoint in the browser) | http://localhost:8081/swagger-ui.html |
| Health check | http://localhost:8081/actuator/health |
| Postman collection (49 requests in 6 folders, 185 automatic checks) | [`postman/Task-API-v1.postman_collection.json`](postman/Task-API-v1.postman_collection.json) |

---

## 1. How to run

**You need:** Java 17+, Maven 3.9+, and PostgreSQL running locally.

```sql
-- once, in psql or pgAdmin
CREATE DATABASE taskmanager_v1;
```

```bash
cd v1-task-api
mvn spring-boot:run
```

The app connects to `localhost:5434/taskmanager_v1` as `postgres`. To use other settings, set environment variables. Nothing in the code needs to change:

```powershell
$env:DB_URL="jdbc:postgresql://localhost:5432/taskmanager_v1"; $env:DB_PASSWORD="secret"; mvn spring-boot:run
```

On startup, **Flyway** creates the tables automatically from `src/main/resources/db/migration/V1__create_users_and_tasks.sql`.

**Run the tests:** `mvn test` runs 29 tests and needs no database. Coverage report: `mvn verify`, then open `target/site/jacoco/index.html`.

**Run the Postman collection:** in Postman choose **Import** and select `postman/Task-API-v1.postman_collection.json`. It has six folders:

| Folder | What it shows |
|---|---|
| 1. Users | Create (first request: *Gideon Samuel*), read, list, update |
| 2. Tasks | Create, read, update (PUT), change status (PATCH), reassign to another user |
| 3. Search & Filter | By status, user, priority and title; pagination, sorting, max page size |
| 4. Error Handling | One sub-folder per status code: 400, 404, 405/415, 409 |
| 5. Delete & Cleanup | Deletes everything the run created |
| 6. Health & API Docs | Health check and the OpenAPI spec |

Click the collection → **Run** to run all 49 requests (185 checks). Or send them one by one from the top: ids and versions are saved from each response and used by the next request automatically. Every request has a short description of what it shows and the expected status code.

---

## 2. Endpoints

| Method | Path | Success | Possible errors |
|---|---|---|---|
| POST | `/api/v1/users` | **201** + `Location` header | 400 invalid, 409 email taken |
| GET | `/api/v1/users?page=0&size=20&sort=name,asc` | **200** page | 400 bad sort field |
| GET | `/api/v1/users/{id}` | **200** | 400 bad id, 404 |
| PUT | `/api/v1/users/{id}` | **200** | 400, 404, 409 email taken or old version |
| DELETE | `/api/v1/users/{id}` | **204** | 404, 409 user still has tasks |
| GET | `/api/v1/users/{id}/tasks?status=TODO` | **200** page | 400, 404 user not found |
| POST | `/api/v1/tasks` | **201** + `Location` header | 400 invalid, 404 user not found |
| GET | `/api/v1/tasks?status=&priority=&userId=&search=&page=&size=&sort=` | **200** page | 400 bad filter or sort |
| GET | `/api/v1/tasks/{id}` | **200** | 400, 404 |
| PUT | `/api/v1/tasks/{id}` | **200** | 400, 404, 409 old version |
| PATCH | `/api/v1/tasks/{id}/status` | **200** | 400, 404 |
| DELETE | `/api/v1/tasks/{id}` | **204** | 404 |

**Search:** every filter on `GET /tasks` is optional, and they combine. For example, `?status=TODO&userId=3&search=demo&sort=dueDate,asc` returns user 3's TODO tasks whose title contains "demo", earliest due date first.

**Allowed values:** `status`: `TODO`, `IN_PROGRESS`, `DONE` · `priority`: `LOW`, `MEDIUM`, `HIGH`.

### Example: create a task

```http
POST /api/v1/tasks
Content-Type: application/json

{ "title": "Prepare sprint demo", "priority": "HIGH", "dueDate": "2026-12-31", "userId": 1 }
```

```http
HTTP/1.1 201 Created
Location: http://localhost:8081/api/v1/tasks/7

{ "id": 7, "title": "Prepare sprint demo", "description": null, "status": "TODO", "priority": "HIGH",
  "dueDate": "2026-12-31", "user": { "id": 1, "name": "Gideon Samuel" }, "version": 0,
  "createdAt": "2026-12-07T10:15:30Z", "updatedAt": "2026-12-07T10:15:30Z" }
```

---

## 3. Error format

Every error has the **same JSON shape**, so a frontend needs only one piece of error-handling code:

```json
{
  "timestamp": "2026-12-07T10:15:30Z",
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

| Status | errorCode | When |
|---|---|---|
| 400 | `VALIDATION_FAILED` | A field breaks a rule (blank title, bad email, due date in the past) |
| 400 | `MALFORMED_REQUEST` | Not valid JSON, or a wrong value such as `"status": "FINISHED"` (the message lists the allowed values) |
| 400 | `INVALID_PARAMETER` | Bad query or path value: `/tasks/abc`, `?status=FINISHED`, `?sort=password` |
| 404 | `RESOURCE_NOT_FOUND` | The user or task id doesn't exist |
| 404 | `ENDPOINT_NOT_FOUND` | The URL doesn't exist |
| 405 | `METHOD_NOT_ALLOWED` | For example, PATCH `/users`. The `Allow` header lists the valid methods |
| 415 | `UNSUPPORTED_MEDIA_TYPE` | The body isn't sent as `application/json` |
| 409 | `DUPLICATE_RESOURCE` | The email is already used |
| 409 | `VERSION_CONFLICT` | Someone else updated the record since you read it |
| 409 | `RESOURCE_IN_USE` | Deleting a user who still has tasks |
| 503 | `SERVICE_UNAVAILABLE` | The database is down. Retry later |
| 500 | `INTERNAL_ERROR` | A bug. The stack trace goes to the server log only, never to the client |

`requestId` is also in the `X-Request-Id` response header and in **every log line** of that request. Given a requestId, you can find the full story in the logs.

---

## 4. Database design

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

| Rule | How the database enforces it |
|---|---|
| Every task has an owner | `user_id NOT NULL` plus a foreign key to `users` |
| You can't delete a user who owns tasks | `ON DELETE RESTRICT` (the API also checks first and returns a clear 409) |
| No two users share an email | `UNIQUE (email)`. Emails are stored in lower case, so `A@x.com` = `a@x.com` |
| Only known statuses and priorities | `CHECK` constraints that match the Java enums |
| Fast search | Index `(user_id, status)` for "a user's tasks, optionally by status"; index `(status)` for "all TODO tasks" |

---

## 5. Project structure

```
src/main/java/com/growfin/taskapi/
├── TaskApiApplication.java      entry point
├── controller/                  HTTP layer: URLs, status codes, @Valid
│   ├── UserController.java
│   └── TaskController.java
├── service/                     business rules + transactions
│   ├── UserService.java
│   ├── TaskService.java
│   └── SortValidator.java
├── repository/                  database access (Spring Data JPA)
│   ├── UserRepository.java
│   └── TaskRepository.java      search query with JOIN FETCH (no N+1)
├── entity/                      tables as Java classes
│   ├── User.java, Task.java
│   └── TaskStatus.java, TaskPriority.java
├── dto/
│   ├── request/                 what clients send (with validation rules)
│   └── response/                what clients receive
├── mapper/                      entity -> response DTO
├── exception/                   custom exceptions + GlobalExceptionHandler
├── filter/RequestIdFilter.java  gives each request an id for logs
└── config/
    ├── OpenApiConfig.java       Swagger title/description
    └── CorsConfig.java          lets the React UI (browser) call the API
```

A request flows **Controller → Service → Repository → Database**, and each layer only talks to the one below it.

---

## 6. Design decisions (and why)

| Decision | Why |
|---|---|
| **DTOs, never entities, in the API** | The API contract stays stable when the database changes, clients can't set fields they shouldn't (id, version, timestamps), and there's no lazy-loading or infinite-JSON-loop risk. |
| **Validation on DTOs + one global exception handler** | Bad input is rejected before any business code runs. Every error has the same shape and the correct status code. |
| **Flyway migrations, `ddl-auto: validate`** | The schema is versioned SQL in git, so it's reviewable and repeatable. Hibernate only *checks* that the entities match, and the app refuses to start if they don't. |
| **Optimistic locking (`version`)** | Two people editing the same task can't silently overwrite each other. The second gets 409 and re-fetches. No database locks are held, so it scales. |
| **`JOIN FETCH` in task queries** | Listing 20 tasks with their user names runs 1 query, not 21 (avoids the N+1 problem). |
| **Pagination everywhere, max page size 100** | No request can load the whole table into memory. |
| **Sort allow-list** | `?sort=anything` can't cause a 500 error. It gets a clear 400 instead. |
| **`@Transactional(readOnly = true)` on services; writes override it** | Reads skip Hibernate dirty-checking (faster). A failed write rolls back completely (atomic). |
| **`open-in-view: false`** | The DB connection is released when the service returns, not after the JSON is written. Hidden queries in controllers are impossible. |
| **Delete user with tasks → 409, not cascade** | Deleting a user should never silently destroy their tasks. The client must decide what to do with them. |
| **Missing user in a task request → 404** | The request refers to a resource that doesn't exist. The message names it ("User with id 99 was not found"). |
| **CORS: only listed origins** | A browser app (the React UI on `localhost:3000` or `5173`) may call the API, but a random website may not. Never `*`. Other origins: set `CORS_ALLOWED_ORIGINS`. |
| **Stateless app, config from environment variables** | Any number of copies can run behind a load balancer. This is exactly what Version 2 does. |
