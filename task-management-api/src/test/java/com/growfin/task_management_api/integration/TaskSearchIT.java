package com.growfin.task_management_api.integration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TaskSearchIT extends ApiTestSupport {
    private static final String TASKS = "/api/tasks";
    private static final String TEST_EMAIL = "gideon@gmail.com";

    @ParameterizedTest(name = "Search with {0} = [{1}]")
    @CsvSource({"status, PENDING", "priority, HIGH", "title, REVIEW", "title, '  Prepare  '"})
    void returnsOnlyTasksThatMatchTheSuppliedFilter(String filter, String value) throws Exception {
        long userId = createUser(TEST_EMAIL);
        long matchingTask = createTask(userId, "Prepare review");
        createTask(taskBody(userId, "Draft notes").put("status", "COMPLETED").put("priority", "LOW"));

        mvc.perform(get(TASKS).param(filter, value))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(matchingTask));
    }

    @Test
    void treatsABlankTitleAsNoTitleFilter() throws Exception {
        long userId = createUser(TEST_EMAIL);
        createTask(userId, "Prepare review");
        createTask(userId, "Draft notes");

        mvc.perform(get(TASKS).param("title", "   "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @ParameterizedTest(name = "{0} = {1} matches nothing")
    @CsvSource({"status, COMPLETED", "priority, LOW", "title, unrelated"})
    void returnsAnEmptyArrayWhenNothingMatches(String filter, String value) throws Exception {
        createTask(createUser(TEST_EMAIL), "Prepare review");

        mvc.perform(get(TASKS).param(filter, value))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @ParameterizedTest(name = "Reject {0} = {1}")
    @CsvSource({
            "status, pending", "status, 1", "priority, URGENT",
            "priority, high", "userId, -1", "userId, not-a-number"
    })
    void rejectsInvalidFilterValues(String filter, String value) throws Exception {
        mvc.perform(get(TASKS).param(filter, value))
                .andExpect(status().isBadRequest());
    }

    @Test
    void sortsResultsByTaskId() throws Exception {
        long userId = createUser(TEST_EMAIL);
        long first = createTask(userId, "Zebra");
        long second = createTask(userId, "Alpha");

        mvc.perform(get(TASKS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(first))
                .andExpect(jsonPath("$[1].id").value(second));
    }

    @Test
    void returns404WhenTheUserFilterRefersToAMissingUser() throws Exception {
        mvc.perform(get(TASKS).param("userId", "999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("User not found with ID: 999"));
    }
}
