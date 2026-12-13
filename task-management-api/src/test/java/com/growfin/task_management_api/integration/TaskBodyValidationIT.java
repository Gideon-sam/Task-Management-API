package com.growfin.task_management_api.integration;

import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TaskBodyValidationIT extends ApiTestSupport {
    private static final String TASKS = "/api/tasks";
    private static final String TEST_EMAIL = "gideon@gmail.com";

    @ParameterizedTest(name = "POST requires {0}")
    @CsvSource({
            "title, Title must not be blank",
            "dueDate, Due date is required",
            "assignedUserId, Assigned user ID is required",
            "priority, Priority is required"
    })
    void createRequiresEachField(String field, String message) throws Exception {
        // Start with a valid body and remove only the field this case checks.
        ObjectNode body = taskBody(createUser(TEST_EMAIL), "Prepare review");
        body.remove(field);

        postTask(body).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString(message)));

        assertEquals(0, tasks.count());
    }

    @ParameterizedTest(name = "PUT requires {0}")
    @CsvSource({
            "title, Title must not be blank",
            "status, Status is required",
            "dueDate, Due date is required",
            "assignedUserId, Assigned user ID is required",
            "priority, Priority is required"
    })
    void fullUpdateRequiresEachField(String field, String message) throws Exception {
        long userId = createUser(TEST_EMAIL);
        long taskId = createTask(userId, "Original title");
        ObjectNode body = taskBody(userId, "Changed title").put("status", "IN_PROGRESS");
        body.remove(field);

        mvc.perform(put(TASKS + "/{id}", taskId).contentType(MediaType.APPLICATION_JSON)
                        .content(body.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString(message)));

        assertEquals("Original title", tasks.findById(taskId).orElseThrow().getTitle());
    }

    @ParameterizedTest(name = "Reject date {0}")
    @ValueSource(strings = {"2026-02-30", "2026-13-01", "18/12/2026"})
    void rejectsInvalidDates(String date) throws Exception {
        ObjectNode body = taskBody(createUser(TEST_EMAIL), "Prepare review").put("dueDate", date);

        postTask(body).andExpect(status().isBadRequest());

        assertEquals(0, tasks.count());
    }

    @ParameterizedTest(name = "Reject assignee ID {0}")
    @ValueSource(strings = {"0", "-1", "1.5", "\"1\"", "true", "null"})
    void requiresAPositiveWholeNumberForTheAssignee(String value) throws Exception {
        ObjectNode body = taskBody(createUser(TEST_EMAIL), "Prepare review");
        body.set("assignedUserId", json.readTree(value));

        postTask(body).andExpect(status().isBadRequest());

        assertEquals(0, tasks.count());
    }

    @ParameterizedTest(name = "Title length {0} returns {1}")
    @CsvSource({"200, 201", "201, 400"})
    void enforcesTheTitleLengthLimit(int length, int expectedStatus) throws Exception {
        ObjectNode body = taskBody(createUser(TEST_EMAIL), "a".repeat(length));

        postTask(body).andExpect(status().is(expectedStatus));
    }

    @ParameterizedTest(name = "Description length {0} returns {1}")
    @CsvSource({"5000, 201", "5001, 400"})
    void enforcesTheDescriptionLengthLimit(int length, int expectedStatus) throws Exception {
        ObjectNode body = taskBody(createUser(TEST_EMAIL), "Prepare review")
                .put("description", "a".repeat(length));

        postTask(body).andExpect(status().is(expectedStatus));
    }

    @ParameterizedTest(name = "Accept date {0}")
    @ValueSource(strings = {"2024-02-29", "2026-01-01"})
    void acceptsValidPastDates(String date) throws Exception {
        ObjectNode body = taskBody(createUser(TEST_EMAIL), "Prepare review").put("dueDate", date);

        postTask(body).andExpect(status().isCreated())
                .andExpect(jsonPath("$.dueDate").value(date));
    }

    @ParameterizedTest(name = "Reject status {0}")
    @ValueSource(strings = {"\"pending\"", "1"})
    void rejectsStatusValuesOutsideTheJsonContract(String value) throws Exception {
        ObjectNode body = taskBody(createUser(TEST_EMAIL), "Prepare review");
        body.set("status", json.readTree(value));

        postTask(body).andExpect(status().isBadRequest());

        assertEquals(0, tasks.count());
    }

    private ResultActions postTask(ObjectNode body) throws Exception {
        return mvc.perform(post(TASKS).contentType(MediaType.APPLICATION_JSON).content(body.toString()));
    }
}
