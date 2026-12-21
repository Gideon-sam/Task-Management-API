-- Run in the selected application database using a setup account with DDL privileges.
CREATE TABLE IF NOT EXISTS users (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL,
    email VARCHAR(254) NOT NULL,
    password_hash VARCHAR(100),
    PRIMARY KEY (id),
    UNIQUE KEY uk_users_email (email)
) ENGINE=InnoDB DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_as_cs;

CREATE TABLE IF NOT EXISTS tasks (
    id BIGINT NOT NULL AUTO_INCREMENT,
    title VARCHAR(200) NOT NULL,
    description VARCHAR(5000),
    due_date DATE NOT NULL,
    status ENUM('COMPLETED', 'IN_PROGRESS', 'PENDING') NOT NULL,
    priority ENUM('HIGH', 'LOW', 'MEDIUM') NOT NULL,
    assigned_to_id BIGINT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_tasks_assigned_to (assigned_to_id),
    KEY idx_tasks_status_id (status, id),
    CONSTRAINT fk_tasks_assigned_to FOREIGN KEY (assigned_to_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_as_cs;

-- Idempotency-Key values sent with POST /api/tasks, and the task each one created.
-- The key is the primary key, so two requests with the same key can never both save a row.
CREATE TABLE IF NOT EXISTS idempotency_keys (
    idempotency_key VARCHAR(36) NOT NULL,
    request_hash VARCHAR(36) NOT NULL,
    task_id BIGINT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (idempotency_key),
    KEY idx_idempotency_keys_created_at (created_at)
) ENGINE=InnoDB DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_as_cs;

-- Emails waiting to be sent (the job queue). Saved in the same transaction as the task.
-- task_id has no foreign key, so deleting a task is never blocked by its email job.
CREATE TABLE IF NOT EXISTS email_jobs (
    id BIGINT NOT NULL AUTO_INCREMENT,
    task_id BIGINT NOT NULL,
    recipient_email VARCHAR(254) NOT NULL,
    subject VARCHAR(255) NOT NULL,
    message VARCHAR(1000) NOT NULL,
    status ENUM('DEAD', 'DONE', 'PENDING') NOT NULL,
    attempts INT NOT NULL,
    next_attempt_at DATETIME(6) NOT NULL,
    last_error VARCHAR(500),
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_email_jobs_status_next_attempt (status, next_attempt_at)
) ENGINE=InnoDB DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_as_cs;
