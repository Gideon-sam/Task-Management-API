package com.growfin.taskapi.controller;

import com.growfin.taskapi.dto.request.CreateTaskRequest;
import com.growfin.taskapi.dto.request.UpdateTaskRequest;
import com.growfin.taskapi.dto.request.UpdateTaskStatusRequest;
import com.growfin.taskapi.dto.response.TaskResponse;
import com.growfin.taskapi.entity.TaskPriority;
import com.growfin.taskapi.entity.TaskStatus;
import com.growfin.taskapi.service.TaskService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/v1/tasks")
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    /** Creates a task. Returns 201 with a Location header. */
    @PostMapping
    public ResponseEntity<TaskResponse> createTask(@Valid @RequestBody CreateTaskRequest request) {
        TaskResponse created = taskService.createTask(request);
        URI location = URI.create("/api/v1/tasks/" + created.id());
        return ResponseEntity.created(location).body(created);
    }

    /** Lists tasks. All filters are optional and can be combined. */
    @GetMapping
    public List<TaskResponse> searchTasks(@RequestParam(required = false) TaskStatus status,
                                          @RequestParam(required = false) TaskPriority priority,
                                          @RequestParam(required = false) Long userId,
                                          @RequestParam(required = false) String search) {
        return taskService.searchTasks(status, priority, userId, search);
    }

    @GetMapping("/{id}")
    public TaskResponse getTask(@PathVariable Long id) {
        return taskService.getTask(id);
    }

    /** Replaces a task. The body must contain the version from the last read. */
    @PutMapping("/{id}")
    public TaskResponse updateTask(@PathVariable Long id, @Valid @RequestBody UpdateTaskRequest request) {
        return taskService.updateTask(id, request);
    }

    @PatchMapping("/{id}/status")
    public TaskResponse updateTaskStatus(@PathVariable Long id, @Valid @RequestBody UpdateTaskStatusRequest request) {
        return taskService.updateTaskStatus(id, request.status());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteTask(@PathVariable Long id) {
        taskService.deleteTask(id);
        return ResponseEntity.noContent().build();
    }
}
