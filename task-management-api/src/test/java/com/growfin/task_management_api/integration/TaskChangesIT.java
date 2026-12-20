package com.growfin.task_management_api.integration;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.growfin.task_management_api.enums.TaskPriority;
import com.growfin.task_management_api.enums.TaskStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.MediaType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TaskChangesIT extends ApiTestSupport {
    private static final String TASK = "/api/tasks/{id}";
    private static final String TEST_EMAIL = "gideon@gmail.com";

    @ParameterizedTest(name = "Store priority {0}")
    @EnumSource(TaskPriority.class)
    void savesEverySupportedPriority(TaskPriority priority) throws Exception {
        long userId = createUser(TEST_EMAIL);
        long taskId = createTask(taskBody(userId, "Prepare review").put("priority", priority.name()));

        assertEquals(priority, tasks.findById(taskId).orElseThrow().getPriority());
    }

    @ParameterizedTest(name = "Set status to {0}")
    @EnumSource(TaskStatus.class)
    void acceptsEverySupportedStatusInAPatch(TaskStatus newStatus) throws Exception {
        long userId = createUser(TEST_EMAIL);
        long taskId = createTask(taskBody(userId, "Prepare review").put("status", "COMPLETED"));
        String body = json.createObjectNode().put("status", newStatus.name()).toString();

        mvc.perform(patch(TASK + "/status", taskId).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(newStatus.name()));

        assertEquals(newStatus, tasks.findById(taskId).orElseThrow().getStatus());
    }

    // Creates a task assigned to a valid user, then tries to reassign it to a user
    // that does not exist (999). Expects 404, and checks that the saved title and
    // status did not change.
    @Test
    void rejectedReassignmentLeavesTheSavedTaskIntact() throws Exception {
        long userId = createUser(TEST_EMAIL);
        long taskId = createTask(userId, "Original title");
        ObjectNode body = taskBody(999L, "Changed title").put("status", "IN_PROGRESS");

        mvc.perform(put(TASK, taskId).contentType(MediaType.APPLICATION_JSON).content(body.toString()))
                .andExpect(status().isNotFound());

        var saved = tasks.findById(taskId).orElseThrow();
        assertEquals("Original title", saved.getTitle());
        assertEquals(TaskStatus.PENDING, saved.getStatus());
    }

    @Test
    void explicitNullClearsAnExistingDescription() throws Exception {
        long userId = createUser(TEST_EMAIL);
        long taskId = createTask(taskBody(userId, "Prepare review").put("description", "Old notes"));
        ObjectNode body = taskBody(userId, "Prepare review").put("status", "PENDING");
        body.putNull("description");

        mvc.perform(put(TASK, taskId).contentType(MediaType.APPLICATION_JSON).content(body.toString()))
                .andExpect(status().isOk());

        assertNull(tasks.findById(taskId).orElseThrow().getDescription());
    }

    @Test
    void reassignmentLetsTheOriginalOwnerBeDeleted() throws Exception {
        long originalOwner = createUser(TEST_EMAIL);
        long newOwner = createUser("ana@gmail.com");
        long taskId = createTask(originalOwner, "Prepare review");
        ObjectNode body = taskBody(newOwner, "Prepare review").put("status", "PENDING");

        mvc.perform(put(TASK, taskId).contentType(MediaType.APPLICATION_JSON).content(body.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedUserId").value(newOwner));
        mvc.perform(delete("/api/users/{id}", originalOwner)).andExpect(status().isOk());

        assertFalse(users.existsById(originalOwner));
        mvc.perform(get(TASK, taskId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedUserId").value(newOwner));
    }

    @Test
    void deletingAnAlreadyDeletedTaskReturns404() throws Exception {
        long taskId = createTask(createUser(TEST_EMAIL), "Prepare review");

        mvc.perform(delete(TASK, taskId)).andExpect(status().isOk());
        mvc.perform(delete(TASK, taskId)).andExpect(status().isNotFound());
    }

    @Test
    void statusPatchReturns404ForAMissingTask() throws Exception {
        mvc.perform(patch(TASK + "/status", 999L).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"COMPLETED"}
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Task not found with ID: 999"));
    }

    @Test
    void fullUpdateReturns404ForAMissingTaskEvenWithAValidAssignee() throws Exception {
        long userId = createUser(TEST_EMAIL);
        ObjectNode body = taskBody(userId, "Prepare review").put("status", "PENDING");

        mvc.perform(put(TASK, 999L).contentType(MediaType.APPLICATION_JSON).content(body.toString()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Task not found with ID: 999"));
    }
}
