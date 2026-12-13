package com.growfin.task_management_api;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import java.sql.DriverManager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class TaskTimestampMigrationIT {
    private static final String SCHEMA = "timestamp_migration_test";

    @Test
    void fillsMissingTimestampsAndKeepsExistingOnes() throws Exception {
        // The script is written for PostgreSQL, so this test runs when the tests use a PostgreSQL database.
        String url = System.getenv().getOrDefault("TEST_DB_URL", "");
        assumeTrue(url.startsWith("jdbc:postgresql:"), "restore-task-timestamps.sql is for PostgreSQL");

        try (var connection = DriverManager.getConnection(
                url, System.getenv("TEST_DB_USERNAME"), System.getenv("TEST_DB_PASSWORD"));
             var sql = connection.createStatement()) {
            // A separate schema keeps this old-style table away from the tables the API tests use.
            sql.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
            sql.execute("CREATE SCHEMA " + SCHEMA);
            sql.execute("SET search_path TO " + SCHEMA);
            try {
                sql.execute("CREATE TABLE tasks (id INT PRIMARY KEY, created_at TIMESTAMP)");
                sql.execute("INSERT INTO tasks VALUES (1, NULL), (2, TIMESTAMP '2026-01-01 12:00:00')");

                ScriptUtils.executeSqlScript(connection, new FileSystemResource("database/restore-task-timestamps.sql"));

                try (var rows = sql.executeQuery("SELECT created_at, updated_at FROM tasks ORDER BY id")) {
                    assertTrue(rows.next());
                    assertNotNull(rows.getTimestamp("created_at"));
                    assertEquals(rows.getTimestamp("created_at"), rows.getTimestamp("updated_at"));
                    assertTrue(rows.next());
                    assertEquals("2026-01-01 12:00:00.0", rows.getTimestamp("created_at").toString());
                    assertEquals(rows.getTimestamp("created_at"), rows.getTimestamp("updated_at"));
                }
            } finally {
                sql.execute("DROP SCHEMA " + SCHEMA + " CASCADE");
            }
        }
    }
}
