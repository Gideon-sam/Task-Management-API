-- Adds the status index to a database that was created before schema.sql included it.
-- New databases get the index from schema.sql, so they do not need this script.
--
-- Why: GET /api/tasks/status/{status} and GET /api/tasks?status=... filter on tasks.status.
-- Without an index MySQL reads every row of tasks. With it, MySQL jumps straight to the
-- matching rows in a B-tree sorted by status.
--
-- Run once, in the application database, as an account with the INDEX privilege
-- (for example the RDS master user). The app's own growfin_app user cannot change tables.
CREATE INDEX idx_tasks_status ON tasks (status);

-- Check that MySQL now uses the index. The "key" column should show idx_tasks_status.
EXPLAIN SELECT id, title FROM tasks WHERE status = 'PENDING';
