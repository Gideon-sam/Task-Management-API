-- Run as the database setup account after creating 'datadog'@'%' with REQUIRE SSL.
CREATE DATABASE IF NOT EXISTS datadog;

GRANT PROCESS, REPLICATION CLIENT ON *.* TO 'datadog'@'%';
GRANT SELECT ON performance_schema.* TO 'datadog'@'%';

-- RDS does not persist changes to these consumers. The Agent can enable them at runtime.
DELIMITER $$
CREATE PROCEDURE IF NOT EXISTS datadog.enable_events_statements_consumers()
    SQL SECURITY DEFINER
BEGIN
    UPDATE performance_schema.setup_consumers
    SET enabled = 'YES'
    WHERE name LIKE 'events_statements_%' OR name = 'events_waits_current';
END $$
DELIMITER ;

GRANT EXECUTE ON PROCEDURE datadog.enable_events_statements_consumers TO 'datadog'@'%';
