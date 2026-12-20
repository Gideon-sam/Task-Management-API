package com.growfin.task_management_api.controller;

import com.growfin.task_management_api.dto.request.UpdateTaskRequest;
import com.growfin.task_management_api.dto.request.UpdateTaskStatusRequest;
import com.growfin.task_management_api.dto.request.TaskRequest;
import com.growfin.task_management_api.dto.response.TaskResponse;
import com.growfin.task_management_api.dto.response.DeleteResponse;
import com.growfin.task_management_api.enums.TaskPriority;
import com.growfin.task_management_api.enums.TaskStatus;
import com.growfin.task_management_api.service.TaskService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/tasks")
public class TaskController {
    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    @PostMapping
    public ResponseEntity<TaskResponse> createTask(@Valid @RequestBody TaskRequest request) {
        TaskResponse response = taskService.createTask(request);
        return ResponseEntity.created(URI.create("/api/tasks/" + response.id())).body(response);
    }

    @GetMapping
    public List<TaskResponse> getAllTasks(@RequestParam(required = false) TaskStatus status,
                                         @RequestParam(required = false) TaskPriority priority,
                                         @RequestParam(required = false) @Positive Long userId,
                                         @RequestParam(required = false) String title) {
        return taskService.getAllTasks(status, priority, userId, title);
    }

    @GetMapping("/{id}")
    public TaskResponse getTaskById(@PathVariable @Positive Long id) {
        return taskService.getTaskById(id);
    }

    @GetMapping("/status/{status}")
    public List<TaskResponse> getTasksByStatus(@PathVariable TaskStatus status) {
        return taskService.getTasksByStatus(status);
    }

    @GetMapping("/user/{userId}")
    public List<TaskResponse> getTasksByUserId(@PathVariable @Positive Long userId) {
        return taskService.getTasksByUserId(userId);
    }

    // The checked token is passed in as "jwt". Its "sub" claim is the ID of the logged-in user.
    @PutMapping("/{id}")
    public TaskResponse updateTask(@PathVariable @Positive Long id, @Valid @RequestBody UpdateTaskRequest request,
                                   @AuthenticationPrincipal Jwt jwt) {
        return taskService.updateTask(id, request, currentUserId(jwt));
    }

    @PatchMapping("/{id}/status")
    public TaskResponse updateTaskStatus(@PathVariable @Positive Long id,
                                         @Valid @RequestBody UpdateTaskStatusRequest request,
                                         @AuthenticationPrincipal Jwt jwt) {
        return taskService.updateTaskStatus(id, request, currentUserId(jwt));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<DeleteResponse> deleteTask(@PathVariable @Positive Long id,
                                                     @AuthenticationPrincipal Jwt jwt) {
        taskService.deleteTask(id, currentUserId(jwt));
        return ResponseEntity.ok(new DeleteResponse(id, "Task deleted successfully"));
    }

    private static Long currentUserId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
