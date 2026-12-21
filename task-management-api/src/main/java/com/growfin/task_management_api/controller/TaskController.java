package com.growfin.task_management_api.controller;

import com.growfin.task_management_api.dto.request.UpdateTaskRequest;
import com.growfin.task_management_api.dto.request.UpdateTaskStatusRequest;
import com.growfin.task_management_api.dto.request.TaskRequest;
import com.growfin.task_management_api.dto.response.TaskPageResponse;
import com.growfin.task_management_api.dto.response.TaskResponse;
import com.growfin.task_management_api.dto.response.DeleteResponse;
import com.growfin.task_management_api.enums.TaskPriority;
import com.growfin.task_management_api.enums.TaskStatus;
import com.growfin.task_management_api.service.IdempotencyService;
import com.growfin.task_management_api.service.TaskService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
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
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/tasks")
public class TaskController {
    private final TaskService taskService;
    private final IdempotencyService idempotencyService;

    public TaskController(TaskService taskService, IdempotencyService idempotencyService) {
        this.taskService = taskService;
        this.idempotencyService = idempotencyService;
    }

    // The optional Idempotency-Key header is a UUID the client makes once and sends again on every retry.
    // With it, a retried request returns the first task instead of creating a second one.
    @PostMapping
    public ResponseEntity<TaskResponse> createTask(@Valid @RequestBody TaskRequest request,
                                                   @RequestHeader(name = "Idempotency-Key", required = false)
                                                   UUID idempotencyKey) {
        TaskResponse response = idempotencyKey == null
                ? taskService.createTask(request)
                : idempotencyService.createTask(idempotencyKey.toString(), request);
        return ResponseEntity.created(URI.create("/api/tasks/" + response.id())).body(response);
    }

    // One page of tasks, newest first: GET /api/tasks?limit=20&after=<nextCursor of the previous page>
    @GetMapping
    public TaskPageResponse getTasks(@RequestParam(required = false) TaskStatus status,
                                     @RequestParam(required = false) TaskPriority priority,
                                     @RequestParam(required = false) @Positive Long userId,
                                     @RequestParam(required = false) String title,
                                     @RequestParam(required = false) @Positive Long after,
                                     @RequestParam(defaultValue = "20")
                                     @Min(value = 1, message = "limit must be at least 1") int limit) {
        return taskService.getTaskPage(status, priority, userId, title, after, limit);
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
