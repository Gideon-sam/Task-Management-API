# Database

PostgreSQL stores two tables: **users** and **tasks**. One user owns many tasks; every task belongs to exactly one user.

## Entity-relationship diagram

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

## Business rules enforced by the database

The service layer checks these rules first to return clear error messages. The database enforces them again, so the data stays correct even when two requests race.

| Rule | Constraint |
|---|---|
| A task always belongs to a user | `user_id NOT NULL` + `fk_tasks_user` foreign key |
| A user with tasks cannot be deleted | `fk_tasks_user ... ON DELETE RESTRICT` |
| Emails are unique | `uk_users_email UNIQUE (email)`; emails are stored in lower case |
| Only known status and priority values | `ck_tasks_status`, `ck_tasks_priority` match the Java enums |
| No blank names or titles | `ck_users_name_not_blank`, `ck_tasks_title_not_blank`: `length(trim(...)) > 0` |
| Concurrent updates are detected | `version` column, incremented by JPA `@Version` |

## Indexes

| Index | Columns | Serves |
|---|---|---|
| `idx_tasks_user_id_status` | `(user_id, status)` | Tasks of a user, with or without a status filter, and the "user still has tasks" check |
| `idx_tasks_status` | `(status)` | Filtering by status alone |
| `uk_users_email` | `(email)` | Duplicate-email checks (created by the unique constraint) |

Primary keys are indexed automatically.

## Migrations

The schema is managed by **Flyway**. Migration scripts live in [`src/main/resources/db/migration`](../src/main/resources/db/migration):

| Version | File | Change |
|---|---|---|
| 1 | `V1__create_users_and_tasks.sql` | Creates both tables, constraints and indexes |

- Flyway runs pending migrations automatically when the application starts and records them in the `flyway_schema_history` table.
- Hibernate runs with `ddl-auto: validate`: it never changes the schema, and the application refuses to start if the entities and the tables do not match.
- A schema change is made by adding a new file (`V2__...sql`); applied migrations are never edited.

## Query design

- **No N+1 queries:** task queries use `JOIN FETCH t.user`, so tasks and their users are loaded in a single SQL statement.
- **Search** is one JPQL query where each filter is optional (`:status IS NULL OR t.status = :status`), so any combination of filters works without building SQL strings.
- **Connection pool:** HikariCP keeps up to `DB_POOL_SIZE` (default 10) connections open and fails fast after 3 seconds if none is available.
