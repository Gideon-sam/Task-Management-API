-- =====================================================================
-- V1: users and tasks
-- One user owns many tasks (one-to-many). Each task belongs to exactly
-- one user (many-to-one), enforced by a NOT NULL foreign key.
-- =====================================================================

CREATE TABLE users (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name        VARCHAR(100)  NOT NULL,
    email       VARCHAR(255)  NOT NULL,
    version     BIGINT        NOT NULL DEFAULT 0,      -- optimistic locking
    created_at  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ   NOT NULL DEFAULT now(),

    -- The service stores emails in lower case, so a plain unique
    -- constraint is enough to make "A@x.com" and "a@x.com" the same user.
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT ck_users_name_not_blank CHECK (length(trim(name)) > 0)
);

CREATE TABLE tasks (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    title        VARCHAR(200)  NOT NULL,
    description  VARCHAR(2000),
    status       VARCHAR(20)   NOT NULL DEFAULT 'TODO',
    priority     VARCHAR(10)   NOT NULL DEFAULT 'MEDIUM',
    due_date     DATE,
    user_id      BIGINT        NOT NULL,
    version      BIGINT        NOT NULL DEFAULT 0,     -- optimistic locking
    created_at   TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ   NOT NULL DEFAULT now(),

    -- ON DELETE RESTRICT: the database itself refuses to delete a user who
    -- still owns tasks. The API checks this first and returns 409, and the
    -- constraint is the safety net if two requests race.
    CONSTRAINT fk_tasks_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE RESTRICT,

    -- The database only accepts values the Java enums know about.
    CONSTRAINT ck_tasks_status   CHECK (status   IN ('TODO', 'IN_PROGRESS', 'DONE')),
    CONSTRAINT ck_tasks_priority CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH')),
    CONSTRAINT ck_tasks_title_not_blank CHECK (length(trim(title)) > 0)
);

-- ---------------------------------------------------------------------
-- Indexes: each one matches a real query the API runs.
-- ---------------------------------------------------------------------

-- GET /tasks?userId=..&status=..  and  GET /users/{id}/tasks
-- A composite index (user_id, status) also serves "WHERE user_id = ?"
-- on its own, because user_id is the leading column. PostgreSQL does
-- not index foreign keys automatically, so this also speeds up the
-- "does this user still have tasks?" check before a delete.
CREATE INDEX idx_tasks_user_id_status ON tasks (user_id, status);

-- GET /tasks?status=..  (status without userId cannot use the index above)
CREATE INDEX idx_tasks_status ON tasks (status);
