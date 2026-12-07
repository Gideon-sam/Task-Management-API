package com.growfin.taskapi.controller;

import com.growfin.taskapi.dto.response.TaskResponse;
import com.growfin.taskapi.dto.response.UserSummary;
import com.growfin.taskapi.entity.TaskPriority;
import com.growfin.taskapi.entity.TaskStatus;
import com.growfin.taskapi.exception.ResourceNotFoundException;
import com.growfin.taskapi.service.TaskService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests the HTTP layer only: URL mapping, JSON in/out, validation and the
 * GlobalExceptionHandler. The service is a mock, so no database is needed.
 */
@WebMvcTest(TaskController.class)
class TaskControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TaskService taskService;

    @Test
    void createTask_returns201WithLocationHeader() throws Exception {
        when(taskService.createTask(any())).thenReturn(sampleTask());

        mockMvc.perform(post("/api/v1/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "title": "Write tests", "userId": 1 }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/v1/tasks/10"))
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.user.name").value("Asha"));
    }

    @Test
    void createTask_withMissingFields_returns400ListingEveryField() throws Exception {
        mockMvc.perform(post("/api/v1/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors.length()").value(2)); // title and userId
    }

    @Test
    void createTask_withUnknownStatus_returns400WithAllowedValues() throws Exception {
        mockMvc.perform(post("/api/v1/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "title": "x", "status": "FINISHED", "userId": 1 }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("MALFORMED_REQUEST"))
                .andExpect(jsonPath("$.message").value(
                        "Invalid value 'FINISHED' for field 'status'. Allowed values: [TODO, IN_PROGRESS, DONE]"));
    }

    @Test
    void getTask_whenServiceThrowsNotFound_returns404() throws Exception {
        when(taskService.getTask(99L)).thenThrow(new ResourceNotFoundException("Task", 99L));

        mockMvc.perform(get("/api/v1/tasks/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Task with id 99 was not found"))
                .andExpect(jsonPath("$.path").value("/api/v1/tasks/99"));
    }

    @Test
    void getTask_withTextId_returns400() throws Exception {
        mockMvc.perform(get("/api/v1/tasks/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_PARAMETER"));
    }

    @Test
    void searchTasks_withUnknownStatus_returns400() throws Exception {
        mockMvc.perform(get("/api/v1/tasks").param("status", "FINISHED"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_PARAMETER"));
    }

    private static TaskResponse sampleTask() {
        return new TaskResponse(10L, "Write tests", null, TaskStatus.TODO, TaskPriority.MEDIUM, null,
                new UserSummary(1L, "Asha"), 0L, Instant.now(), Instant.now());
    }
}
