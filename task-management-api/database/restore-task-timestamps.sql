-- Run once before starting the updated app against an existing tasks table.
-- Compatible with PostgreSQL and H2. Existing non-null timestamps are preserved.
ALTER TABLE tasks ADD COLUMN IF NOT EXISTS created_at TIMESTAMP;
ALTER TABLE tasks ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP;

-- Missing historical timestamps are unknown; use migration time in UTC.
UPDATE tasks
SET created_at = COALESCE(created_at, updated_at, CAST(CURRENT_TIMESTAMP AT TIME ZONE 'UTC' AS TIMESTAMP)),
    updated_at = COALESCE(updated_at, created_at, CAST(CURRENT_TIMESTAMP AT TIME ZONE 'UTC' AS TIMESTAMP))
WHERE created_at IS NULL OR updated_at IS NULL;

ALTER TABLE tasks ALTER COLUMN created_at SET NOT NULL;
ALTER TABLE tasks ALTER COLUMN updated_at SET NOT NULL;
