package com.growfin.task_management_api.integration;

import com.growfin.task_management_api.entity.Task;
import com.growfin.task_management_api.enums.TaskStatus;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.time.LocalDateTime;

import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TaskApiIT extends ApiTestSupport {
    private static final String TASKS = "/api/tasks";
    private static final String TASK_BY_ID = TASKS + "/{id}";
    private static final String TASK_STATUS = TASK_BY_ID + "/status";

    @Test
    void createsTaskWithDefaultStatusAndAssignee() throws Exception {
        long userId = createUser("gideon@gmail.com");
        long taskId = createTask(userId, "Prepare review");

        mvc.perform(get(TASK_BY_ID, taskId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.assignedUserId").value(userId))
                .andExpect(jsonPath("$.assignedUserName").value("Gideon"))
                .andExpect(jsonPath("$.createdAt").isString())
                .andExpect(jsonPath("$.updatedAt").isString());
    }

    @Test
    void acceptsExplicitStatusAndDescriptionOnCreation() throws Exception {
        long userId = createUser("gideon@gmail.com");
        String body = """
                {
                    "title":"Prepare review",
                    "description":"List open questions",
                    "dueDate":"2026-12-18",
                    "assignedUserId":%d,
                    "priority":"LOW",
                    "status":"IN_PROGRESS"
                }
                """.formatted(userId);

        mvc.perform(post(TASKS).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", startsWith(TASKS + "/")))
                .andExpect(jsonPath("$.description").value("List open questions"))
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));
    }

    @Test
    void listsAllTasksWhenNoFiltersAreSupplied() throws Exception {
        long userId = createUser("gideon@gmail.com");
        long taskId = createTask(userId, "Prepare review");

        mvc.perform(get(TASKS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(taskId))
                .andExpect(jsonPath("$.nextCursor").isEmpty());
    }

    // Verify that multiple search filters work together correctly
    // and that % is treated as a literal character in the title.
    @Test
    void combinesFiltersAndTreatsPercentAsPartOfTheTitle() throws Exception {
        long userId = createUser("gideon@gmail.com");
        long otherUser = createUser("other@gmail.com");
        long expected = createTask(userId, "Growfin 50% done");
        createTask(userId, "Growfin 50 items");
        createTask(otherUser, "Growfin 50% done");

        mvc.perform(get(TASKS)
                        .param("status", "PENDING").param("priority", "HIGH")
                        .param("userId", Long.toString(userId)).param("title", "  GROWFIN 50%  "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(expected));
    }

    @Test
    void listsTasksByStatus() throws Exception {
        long userId = createUser("gideon@gmail.com");
        long taskId = createTask(userId, "Prepare review");

        mvc.perform(get(TASKS + "/status/{status}", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(taskId));
    }

    @Test
    void listsTasksByUser() throws Exception {
        long userId = createUser("gideon@gmail.com");
        long taskId = createTask(userId, "Prepare review");

        mvc.perform(get(TASKS + "/user/{userId}", userId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(taskId));
    }

    @Test
    void fullUpdateReassignsTaskAndKeepsItsCreationTime() throws Exception {
        long firstUser = createUser("gideon@gmail.com");
        long secondUser = createUser("other@gmail.com");
        long taskId = createTask(firstUser, "Prepare review");
        LocalDateTime originalCreationTime = tasks.findById(taskId).orElseThrow().getCreatedAt();
        String body = """
                {"title":"Present review","dueDate":"2026-12-19","assignedUserId":%d,
                 "status":"IN_PROGRESS","priority":"MEDIUM"}
                """.formatted(secondUser);

        mvc.perform(put(TASK_BY_ID, taskId).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedUserId").value(secondUser))
                .andExpect(jsonPath("$.priority").value("MEDIUM"));

        Task saved = tasks.findById(taskId).orElseThrow();
        assertEquals("Present review", saved.getTitle());
        assertEquals(originalCreationTime, saved.getCreatedAt());
        assertNull(saved.getDescription());
    }

    @Test
    void statusUpdateDoesNotReplaceOtherFields() throws Exception {
        long userId = createUser("gideon@gmail.com");
        long taskId = createTask(userId, "Prepare review");

        mvc.perform(patch(TASK_STATUS, taskId).contentType(MediaType.APPLICATION_JSON).content("""
                        {"status":"COMPLETED"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Prepare review"))
                .andExpect(jsonPath("$.priority").value("HIGH"));

        assertEquals(TaskStatus.COMPLETED, tasks.findById(taskId).orElseThrow().getStatus());
    }

    @Test
    void deletesTaskAndKeepsItsUser() throws Exception {
        long userId = createUser("gideon@gmail.com");
        long taskId = createTask(userId, "Prepare review");

        mvc.perform(delete(TASK_BY_ID, taskId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(taskId));

        assertFalse(tasks.existsById(taskId));
        assertTrue(users.existsById(userId));
    }
}
