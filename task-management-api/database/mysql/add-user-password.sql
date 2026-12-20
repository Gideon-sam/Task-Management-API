-- Adds the password column to a database that was created before login existed.
-- New databases get the column from schema.sql, so they do not need this script.
--
-- The column holds a BCrypt hash, never the password itself. Users created before this change
-- have no hash, so they cannot log in; create a new user with a password instead.
--
-- Run once, in the application database, as an account that can change tables
-- (for example the RDS master user). The app's own growfin_app user cannot change tables.
ALTER TABLE users ADD COLUMN password_hash VARCHAR(100) NULL AFTER email;
