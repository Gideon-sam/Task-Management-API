-- Users own tasks: one user has many tasks, each task belongs to exactly one user.

CREATE TABLE users (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name        VARCHAR(100)  NOT NULL,
    email       VARCHAR(255)  NOT NULL,
    version     BIGINT        NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ   NOT NULL DEFAULT now(),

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
    version      BIGINT        NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ   NOT NULL DEFAULT now(),

    -- A user who still owns tasks cannot be deleted.
    CONSTRAINT fk_tasks_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE RESTRICT,

    CONSTRAINT ck_tasks_status   CHECK (status   IN ('TODO', 'IN_PROGRESS', 'DONE')),
    CONSTRAINT ck_tasks_priority CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH')),
    CONSTRAINT ck_tasks_title_not_blank CHECK (length(trim(title)) > 0)
);

-- Serves filters by user (alone or with status) and the "user still has tasks" check.
CREATE INDEX idx_tasks_user_id_status ON tasks (user_id, status);

-- Serves filters by status without a user.
CREATE INDEX idx_tasks_status ON tasks (status);
