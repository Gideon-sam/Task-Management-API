package com.growfin.task_management_api;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import java.sql.DriverManager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TaskTimestampMigrationIT {
    @Test
    void fillsMissingTimestampsAndKeepsExistingOnes() throws Exception {
        try (var connection = DriverManager.getConnection("jdbc:h2:mem:migration;MODE=PostgreSQL");
             var sql = connection.createStatement()) {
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
        }
    }
}
