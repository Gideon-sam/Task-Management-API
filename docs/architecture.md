# Architecture

## Overview

![Architecture](images/architecture.png)

The API is a single Spring Boot application in front of one PostgreSQL database. It is **stateless**: no session or user data is kept in memory between requests, so every request can be handled on its own.

## Layers

| Layer | Package | Responsibility | Never does |
|---|---|---|---|
| Filter | `filter` | Assigns a request id to every request | Business logic |
| Controller | `controller` | Maps URLs to methods, validates the body with `@Valid`, chooses status codes | Talk to the database |
| Service | `service` | Business rules, defaults, version checks, transactions | Know about HTTP |
| Repository | `repository` | Database access through Spring Data JPA | Business decisions |
| Mapper | `mapper` | Converts entities to response DTOs | Hold state |
| Error handler | `exception` | Converts every exception into the standard error JSON | Hide errors from the logs |

Each layer only calls the layer below it. Entities stay inside the service layer; the outside world only sees DTOs (`dto/request` and `dto/response`, written as Java records).

## Request lifecycle

Creating a task, step by step:

```mermaid
sequenceDiagram
    autonumber
    participant C as Client
    participant F as RequestIdFilter
    participant TC as TaskController
    participant TS as TaskService
    participant DB as PostgreSQL

    C->>F: POST /api/v1/tasks (JSON body)
    F->>TC: request with X-Request-Id
    TC->>TC: @Valid checks the body
    TC->>TS: createTask(request)
    TS->>DB: SELECT the user (404 if missing)
    TS->>DB: INSERT the task (inside @Transactional)
    TS-->>TC: TaskResponse (built by TaskMapper)
    TC-->>C: 201 Created + Location header
```

1. **`RequestIdFilter`** reuses a valid incoming `X-Request-Id` or generates a UUID, stores it in the logging context (MDC) and adds it to the response.
2. **`TaskController`** receives the JSON as a `CreateTaskRequest` record. `@Valid` runs the Bean Validation rules; if any field is invalid the request stops here with `400`.
3. **`TaskService.createTask`** loads the user, applies the defaults (`TODO`, `MEDIUM`) and saves the task. The method is `@Transactional`, so everything is committed together or rolled back together.
4. **`TaskMapper`** converts the saved entity into a `TaskResponse`.
5. The controller returns `201 Created` with a `Location` header pointing to the new task.

If any step throws an exception, the **`GlobalExceptionHandler`** turns it into the standard error response. See [error-handling.md](error-handling.md).

## Cross-cutting concerns

| Concern | Implementation |
|---|---|
| Request tracing | `RequestIdFilter` puts the request id in the MDC; the log pattern prints it on every line |
| CORS | `CorsConfig` allows only the origins in `CORS_ALLOWED_ORIGINS` and exposes the `Location` and `X-Request-Id` headers |
| API documentation | springdoc generates the OpenAPI specification and Swagger UI from the controllers; `OpenApiConfig` sets the title and description |
| Health and metrics | Spring Boot Actuator exposes `health` (including the database), `info` and `metrics` |
| Configuration | Every environment-specific value in `application.yml` can be overridden by an environment variable |
| Error safety | `server.error.include-stacktrace: never`; unexpected errors are logged in full but clients only receive a generic message |

## Design decisions

**DTOs instead of entities in the API.**
The API contract stays stable when the tables change, clients cannot set fields such as `id` or `version`, and lazy-loading problems cannot reach the JSON layer.

**Optimistic locking.**
Each update must carry the `version` the client last read. The service compares it explicitly and returns `409 VERSION_CONFLICT` when it is outdated. JPA `@Version` additionally catches two updates that arrive at the same moment. No database locks are held between requests.

**No N+1 queries.**
Task queries use `JOIN FETCH t.user`, so a list of tasks and their users is loaded in one SQL query instead of one query per task. `open-in-view` is disabled, so no query can run outside the service layer.

**Database constraints as a safety net.**
The service checks business rules first to return clear messages. Unique, foreign-key and check constraints still protect the data if two requests race past those checks.

**Restrict instead of cascade.**
Deleting a user never silently deletes their tasks. The client must delete or reassign the tasks first; otherwise the API returns `409 RESOURCE_IN_USE`.

**Unchecked custom exceptions.**
Services throw small `RuntimeException` subclasses such as `ResourceNotFoundException`. Spring's `@Transactional` rolls back automatically on unchecked exceptions, and one `@RestControllerAdvice` maps each exception to its status code, so controllers contain no `try`/`catch`.

**Schema owned by migrations.**
Flyway creates and evolves the schema from versioned SQL files. Hibernate only validates (`ddl-auto: validate`), so the application refuses to start if the code and the database disagree.

**Configuration through environment variables.**
The same jar runs on a laptop, in a container or on a server without code changes.

**Versioned URLs.**
All endpoints live under `/api/v1`, so a future incompatible version can be added alongside without breaking existing clients.
