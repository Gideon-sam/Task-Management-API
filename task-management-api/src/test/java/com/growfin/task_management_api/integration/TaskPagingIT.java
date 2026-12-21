package com.growfin.task_management_api.integration;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// GET /api/tasks?limit=..&after=.. (cursor pagination), against the real database.
class TaskPagingIT extends ApiTestSupport {
    private static final String TASKS = "/api/tasks";

    // The brief's test: page through with limit=10 while new tasks are being created.
    // Every task that existed at the start appears exactly once, newest first, and paging ends.
    @Test
    void pagingWhileTasksAreCreatedNeverRepeatsOrSkipsATask() throws Exception {
        long userId = createUser("gideon@gmail.com");
        List<Long> created = new ArrayList<>();
        for (int i = 1; i <= 25; i++) {
            created.add(createTask(userId, "Task " + i));
        }

        List<Long> seen = new ArrayList<>();
        String cursor = null;
        int pages = 0;
        do {
            JsonNode page = getPage(cursor, "10", null);
            page.get("items").forEach(item -> seen.add(item.get("id").asLong()));
            cursor = page.get("nextCursor").isNull() ? null : page.get("nextCursor").asText();
            pages++;
            // Someone else creates a task between our pages.
            createTask(userId, "Created while paging " + pages);
        } while (cursor != null);

        assertEquals(3, pages);                                          // 10 + 10 + 5
        assertEquals(25, seen.size());                                   // nothing skipped
        assertEquals(25, new HashSet<>(seen).size());                    // nothing repeated
        Collections.reverse(created);
        assertEquals(created, seen);                                     // newest first
    }

    @Test
    void theDefaultPageSizeIs20() throws Exception {
        long userId = createUser("gideon@gmail.com");
        for (int i = 1; i <= 21; i++) {
            createTask(userId, "Task " + i);
        }

        JsonNode page = getPage(null, null, null);

        assertEquals(20, page.get("items").size());
        assertFalse(page.get("nextCursor").isNull());
    }

    // The status filter keeps working on every page.
    @Test
    void theStatusFilterWorksWithTheCursor() throws Exception {
        long userId = createUser("gideon@gmail.com");
        Set<Long> pending = new HashSet<>();
        for (int i = 1; i <= 5; i++) {
            pending.add(createTask(userId, "Pending " + i));
            createTask(taskBody(userId, "Done " + i).put("status", "COMPLETED"));
        }

        JsonNode first = getPage(null, "3", "PENDING");
        JsonNode second = getPage(first.get("nextCursor").asText(), "3", "PENDING");

        Set<Long> seen = new HashSet<>();
        first.get("items").forEach(item -> seen.add(item.get("id").asLong()));
        second.get("items").forEach(item -> seen.add(item.get("id").asLong()));
        assertEquals(pending, seen);
        assertTrue(second.get("nextCursor").isNull());
    }

    @ParameterizedTest(name = "{0} = {1} is refused")
    @CsvSource({"limit, 0", "limit, -5", "limit, ten", "after, 0", "after, -1", "after, abc"})
    void rejectsAnInvalidLimitOrCursor(String parameter, String value) throws Exception {
        mvc.perform(get(TASKS).param(parameter, value))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    private JsonNode getPage(String after, String limit, String status) throws Exception {
        var request = get(TASKS);
        if (after != null) {
            request.param("after", after);
        }
        if (limit != null) {
            request.param("limit", limit);
        }
        if (status != null) {
            request.param("status", status);
        }
        String body = mvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body);
    }
}
