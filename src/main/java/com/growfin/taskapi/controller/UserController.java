package com.growfin.taskapi.controller;

import com.growfin.taskapi.dto.request.CreateUserRequest;
import com.growfin.taskapi.dto.request.UpdateUserRequest;
import com.growfin.taskapi.dto.response.PageResponse;
import com.growfin.taskapi.dto.response.TaskResponse;
import com.growfin.taskapi.dto.response.UserResponse;
import com.growfin.taskapi.entity.TaskStatus;
import com.growfin.taskapi.service.TaskService;
import com.growfin.taskapi.service.UserService;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

/**
 * HTTP endpoints for users.
 * <p>
 * A controller only does the HTTP part: read the request (@Valid checks the
 * body), call the service, return the response with the right status code.
 */
@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final UserService userService;
    private final TaskService taskService;

    public UserController(UserService userService, TaskService taskService) {
        this.userService = userService;
        this.taskService = taskService;
    }

    /** POST /api/v1/users : create a user. Returns 201 Created and a Location header. */
    @PostMapping
    public ResponseEntity<UserResponse> createUser(@Valid @RequestBody CreateUserRequest request) {
        UserResponse created = userService.createUser(request);
        URI location = URI.create("/api/v1/users/" + created.id());
        return ResponseEntity.created(location).body(created);
    }

    /** GET /api/v1/users?page=0&size=20&sort=name,asc : one page of users. */
    @GetMapping
    public PageResponse<UserResponse> listUsers(
            @ParameterObject @PageableDefault(sort = "id", direction = Sort.Direction.ASC) Pageable pageable) {
        return userService.listUsers(pageable);
    }

    /** GET /api/v1/users/{id} : one user (404 if it doesn't exist). */
    @GetMapping("/{id}")
    public UserResponse getUser(@PathVariable Long id) {
        return userService.getUser(id);
    }

    /** PUT /api/v1/users/{id} : replace name and email. Send the version from your last GET. */
    @PutMapping("/{id}")
    public UserResponse updateUser(@PathVariable Long id, @Valid @RequestBody UpdateUserRequest request) {
        return userService.updateUser(id, request);
    }

    /** DELETE /api/v1/users/{id} : 204 No Content. Refused with 409 if the user still has tasks. */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteUser(@PathVariable Long id) {
        userService.deleteUser(id);
        return ResponseEntity.noContent().build();
    }

    /** GET /api/v1/users/{id}/tasks?status=DONE : the tasks of one user. */
    @GetMapping("/{id}/tasks")
    public PageResponse<TaskResponse> getTasksOfUser(
            @PathVariable Long id,
            @RequestParam(required = false) TaskStatus status,
            @ParameterObject @PageableDefault(sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return taskService.getTasksOfUser(id, status, pageable);
    }
}
