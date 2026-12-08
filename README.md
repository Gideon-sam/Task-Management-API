<div align="center">

# Task Management API

**A layered REST API for managing users and the tasks assigned to them**

[![CI](https://github.com/Gideon-sam/Task-Management-API/actions/workflows/ci.yml/badge.svg)](https://github.com/Gideon-sam/Task-Management-API/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-17-ED8B00?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-4.2-6DB33F?logo=springboot&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-14+-4169E1?logo=postgresql&logoColor=white)
![Maven](https://img.shields.io/badge/Maven-3.9-C71A36?logo=apachemaven&logoColor=white)

[Quick start](#quick-start) •
[API reference](docs/api-reference.md) •
[Architecture](docs/architecture.md) •
[Testing](docs/testing.md) •
[Version 2](version-2/README.md)

</div>

---

## Overview

Task Management API exposes 12 REST endpoints to create, read, update, delete and search **users** and **tasks**. It is built with Spring Boot and PostgreSQL and focuses on the qualities expected from a real backend service: clear validation messages, one consistent error format, safe concurrent updates, data integrity enforced in the database, and documentation and tests for every endpoint.

## Highlights

| Feature | What it means |
|---|---|
| **Complete CRUD** | Users and tasks under `/api/v1`, with task search by status, priority, user and title |
| **Clear validation** | Every invalid field is reported with its own message in a single response |
| **Consistent errors** | One JSON error format with 13 stable error codes and a request id |
| **Safe concurrent updates** | Optimistic locking returns `409` instead of silently overwriting newer data |
| **Data integrity** | Foreign-key, unique and check constraints back up every business rule |
| **Efficient queries** | `JOIN FETCH` loads tasks and their users in one query; indexes on the common filters |
| **Traceable requests** | Every response and every log line carries an `X-Request-Id` |
| **Documented and tested** | Swagger UI, 30 automated tests, 171 Postman assertions and a JMeter load test |

## Architecture

![Architecture](docs/images/architecture.png)

Requests pass through four layers, each with one responsibility:

```
Client ──▶ Controller ──▶ Service ──▶ Repository ──▶ PostgreSQL
           HTTP, @Valid    rules,       Spring Data
                           @Transactional  JPA
                 ▲
                 └── GlobalExceptionHandler turns every exception into the standard error JSON
```

Entities never leave the service layer: controllers accept request DTOs and return response DTOs. See [docs/architecture.md](docs/architecture.md) for the request lifecycle and the design decisions.

## Tech stack

| Area | Technology |
|---|---|
| Language | Java 17 |
| Framework | Spring Boot 4.2 — Spring MVC, Spring Data JPA (Hibernate), Bean Validation, Actuator |
| Database | PostgreSQL, versioned schema migrations with Flyway |
| API documentation | springdoc-openapi (Swagger UI) |
| Testing | JUnit 5, Mockito, MockMvc, AssertJ, JaCoCo, Postman / Newman, Apache JMeter |
| Build and CI | Maven, GitHub Actions |

## Quick start

**Prerequisites:** JDK 17+, Maven 3.9+, PostgreSQL 14+

```bash
# 1. Create the database (tables are created by Flyway on startup)
psql -U postgres -c "CREATE DATABASE taskmanager;"

# 2. Point the application at your database
export DB_URL=jdbc:postgresql://localhost:5432/taskmanager
export DB_USERNAME=postgres
export DB_PASSWORD=your-password

# 3. Run
mvn spring-boot:run
```

The API starts on port `8081`:

| URL | Purpose |
|---|---|
| http://localhost:8081/swagger-ui.html | Interactive API documentation |
| http://localhost:8081/v3/api-docs | OpenAPI specification (JSON) |
| http://localhost:8081/actuator/health | Health check, including the database |

PowerShell commands, every configuration option and troubleshooting tips are in [docs/getting-started.md](docs/getting-started.md).

## API at a glance

Base URL: `http://localhost:8081/api/v1`

| Method | Endpoint | Description | Success |
|---|---|---|---|
| `POST` | `/users` | Create a user | `201` |
| `GET` | `/users` | List all users | `200` |
| `GET` | `/users/{id}` | Get a user | `200` |
| `PUT` | `/users/{id}` | Update a user | `200` |
| `DELETE` | `/users/{id}` | Delete a user who has no tasks | `204` |
| `GET` | `/users/{id}/tasks` | List a user's tasks, optionally by `status` | `200` |
| `POST` | `/tasks` | Create a task | `201` |
| `GET` | `/tasks` | Search tasks by `status`, `priority`, `userId` and `search` | `200` |
| `GET` | `/tasks/{id}` | Get a task | `200` |
| `PUT` | `/tasks/{id}` | Update a task, including reassigning it | `200` |
| `PATCH` | `/tasks/{id}/status` | Change only the status | `200` |
| `DELETE` | `/tasks/{id}` | Delete a task | `204` |

```bash
curl -X POST http://localhost:8081/api/v1/tasks \
  -H "Content-Type: application/json" \
  -d '{"title": "Prepare sprint demo", "priority": "HIGH", "dueDate": "2026-12-31", "userId": 1}'
```

Request and response examples, validation rules and enum values: [docs/api-reference.md](docs/api-reference.md).

## Error handling

Every error, from a missing field to a lost database connection, returns the same structure:

```json
{
  "timestamp": "2026-12-08T10:20:00.789Z",
  "status": 409,
  "error": "Conflict",
  "errorCode": "VERSION_CONFLICT",
  "message": "Task with id 1 was changed by someone else (you sent version 0, current version is 1). Get it again and retry.",
  "path": "/api/v1/tasks/1",
  "requestId": "3b1d9c2a-6f0e-4c55-9a8e-2f1c7d4b8e10"
}
```

All 13 error codes and how the handler works: [docs/error-handling.md](docs/error-handling.md).

## Testing and performance

| Check | Result |
|---|---|
| Unit and controller tests (`mvn verify`) | **30 tests**, all passing, run on every push by GitHub Actions |
| Postman collection (Newman) | **46 requests, 171 assertions**, 0 failures |
| Load test: 100 users over 10 s (JMeter) | 1,001 requests, **0 errors**, average **4 ms**, p99 **11 ms** |
| Load test: 100 users at once (JMeter) | 4,001 requests, **0 errors**, median **32 ms**, 439 requests/s |

Details, screenshots of the JMeter reports and how to reproduce every number: [docs/testing.md](docs/testing.md) and [jmeter/](jmeter/README.md).

## Documentation

| Document | Contents |
|---|---|
| [Getting started](docs/getting-started.md) | Installation, configuration, running and verifying the API |
| [Architecture](docs/architecture.md) | Layers, request lifecycle, cross-cutting concerns, design decisions |
| [API reference](docs/api-reference.md) | Every endpoint with examples, validation rules and enum values |
| [Error handling](docs/error-handling.md) | Error format, all error codes, how exceptions become responses |
| [Database](docs/database.md) | Schema, constraints, indexes and migrations |
| [Testing](docs/testing.md) | Unit tests, Postman collection and load test results |
| [Load test](jmeter/README.md) | JMeter test plan, how to run it, full results and report screenshots |
| [Version 2](version-2/README.md) | The scalable version: architecture, summary and upcoming improvements |

## Project structure

```
├── .github/workflows/ci.yml     Build and test on every push and pull request
├── docs/                        Project documentation and the architecture diagram
├── jmeter/                      Load test plan, runner script, results and screenshots
├── postman/                     Postman collection covering every endpoint
├── version-2/                   Overview of the scalable Version 2
└── src
    ├── main/java/com/growfin/taskapi
    │   ├── config/              CORS and OpenAPI configuration
    │   ├── controller/          REST controllers
    │   ├── dto/                 Request and response records
    │   ├── entity/              JPA entities and enums
    │   ├── exception/           Custom exceptions, error format, global handler
    │   ├── filter/              Request id filter
    │   ├── mapper/              Entity to DTO conversion
    │   ├── repository/          Spring Data JPA repositories
    │   └── service/             Business logic and transactions
    ├── main/resources
    │   ├── application.yml      Configuration
    │   └── db/migration/        Flyway migrations
    └── test/java/...            Unit and controller tests
```

## Version 2

Version 2 takes this API and prepares it for scale and failure:

- **Two application instances** behind an **nginx** load balancer
- **Duplicate-safe task creation** with an `Idempotency-Key` header stored in **Redis**
- **Transactional outbox** and **RabbitMQ** with a dead letter queue, so no task event is lost
- **Circuit breaker**, **pagination** and optional **Datadog** monitoring

Read the overview, the architecture diagram and the planned improvements in [version-2/](version-2/README.md).

## Roadmap

- [ ] Authentication and authorisation with Spring Security and JWT
- [ ] Pagination and sorting for list endpoints (available in Version 2)
- [ ] Integration tests against a real PostgreSQL with Testcontainers
- [ ] Docker image and `docker-compose.yml` for a one-command setup

## Author

**Gideon Samuel** — [@Gideon-sam](https://github.com/Gideon-sam)
