-- Upgrades a database made before idempotency keys, cursor paging and email jobs existed.
-- New databases get all of this from schema.sql, so they do not need this script.
--
-- Run once, in the application database, as an account that can change tables
-- (for example the RDS master user). The app's own growfin_app user cannot change tables.

-- 1. Cursor paging reads "status = ? AND id < ? ORDER BY id DESC". An index on (status, id)
--    holds the rows in exactly that order, so it replaces the old index on status alone.
--    If MySQL says idx_tasks_status does not exist, run the ADD INDEX part on its own.
ALTER TABLE tasks DROP INDEX idx_tasks_status, ADD INDEX idx_tasks_status_id (status, id);

-- 2. Idempotency-Key values sent with POST /api/tasks.
CREATE TABLE IF NOT EXISTS idempotency_keys (
    idempotency_key VARCHAR(36) NOT NULL,
    request_hash VARCHAR(36) NOT NULL,
    task_id BIGINT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (idempotency_key),
    KEY idx_idempotency_keys_created_at (created_at)
) ENGINE=InnoDB DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_as_cs;

-- 3. The email job queue.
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

-- Check: the "key" column should show idx_tasks_status_id.
EXPLAIN SELECT id FROM tasks WHERE status = 'PENDING' AND id < 1000 ORDER BY id DESC LIMIT 21;
