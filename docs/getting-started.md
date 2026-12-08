# Getting started

This guide takes you from a fresh clone to a running, verified API.

## Prerequisites

| Tool | Version | Check with |
|---|---|---|
| JDK | 17 or newer | `java -version` |
| Maven | 3.9 or newer | `mvn -version` |
| PostgreSQL | 14 or newer | `psql --version` |

## 1. Create the database

```sql
CREATE DATABASE taskmanager;
```

Only the empty database is needed. When the application starts, Flyway creates the tables from [`V1__create_users_and_tasks.sql`](../src/main/resources/db/migration/V1__create_users_and_tasks.sql).

## 2. Configure the connection

The defaults in [`application.yml`](../src/main/resources/application.yml) match a local development setup. Override them with environment variables when your database is different:

**PowerShell**

```powershell
$env:DB_URL = "jdbc:postgresql://localhost:5432/taskmanager"
$env:DB_USERNAME = "postgres"
$env:DB_PASSWORD = "your-password"
```

**bash**

```bash
export DB_URL=jdbc:postgresql://localhost:5432/taskmanager
export DB_USERNAME=postgres
export DB_PASSWORD=your-password
```

### All configuration options

| Variable | Default | Description |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5434/taskmanager` | JDBC URL of the database |
| `DB_USERNAME` | `postgres` | Database user |
| `DB_PASSWORD` | `123` | Database password (local development default only) |
| `DB_POOL_SIZE` | `10` | Maximum number of pooled database connections |
| `SERVER_PORT` | `8081` | HTTP port of the API |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:3000,http://localhost:5173` | Comma-separated browser origins allowed to call the API |

## 3. Run the API

**With Maven (development):**

```bash
mvn spring-boot:run
```

**As a jar (closer to production):**

```bash
mvn clean package
java -jar target/task-management-api-1.0.0.jar
```

The application is ready when the log shows `Started TaskApiApplication`.

## 4. Verify it works

```bash
curl http://localhost:8081/actuator/health
```

```json
{ "status": "UP", "components": { "db": { "status": "UP" }, ... } }
```

Then open **http://localhost:8081/swagger-ui.html** to try every endpoint from the browser, or import the [Postman collection](../postman/Task-Management-API.postman_collection.json).

| URL | Purpose |
|---|---|
| http://localhost:8081/swagger-ui.html | Swagger UI |
| http://localhost:8081/v3/api-docs | OpenAPI specification (JSON) |
| http://localhost:8081/actuator/health | Application and database health |
| http://localhost:8081/actuator/metrics | Runtime metrics, for example `hikaricp.connections.active` |

## 5. Run the tests

```bash
mvn test      # 30 unit and controller tests, no database needed
mvn verify    # tests plus the JaCoCo coverage report in target/site/jacoco/index.html
```

See [testing.md](testing.md) for the Postman collection and the load test.

## Troubleshooting

| Symptom | Cause and fix |
|---|---|
| `Connection to localhost:5434 refused` on startup | PostgreSQL is not running, or listens on another port. Start it or set `DB_URL`. |
| `password authentication failed` | Set `DB_USERNAME` and `DB_PASSWORD` to your PostgreSQL credentials. |
| `database "taskmanager" does not exist` | Run step 1. |
| `Port 8081 was already in use` | Stop the other process or set `SERVER_PORT`. |
| `Schema-validation: missing table` | Flyway did not run against this database. Check that `DB_URL` points to the database you created. |
| API returns `503 SERVICE_UNAVAILABLE` | The database stopped while the API was running. Start it again; the API recovers on its own. |
