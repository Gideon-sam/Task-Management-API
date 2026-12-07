package com.growfin.taskapi.controller;

import com.growfin.taskapi.dto.request.CreateUserRequest;
import com.growfin.taskapi.dto.request.UpdateUserRequest;
import com.growfin.taskapi.dto.response.PageResponse;
import com.growfin.taskapi.dto.response.TaskResponse;
import com.growfin.taskapi.dto.response.UserResponse;
import com.growfin.taskapi.entity.TaskStatus;
import com.growfin.taskapi.service.TaskService;
import com.growfin.taskapi.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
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
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

/**
 * HTTP endpoints for users. The controller only translates HTTP to Java and
 * back: it validates input (@Valid), calls the service, and picks the status code.
 */
@RestController
@RequestMapping("/api/v1/users")
@Tag(name = "Users", description = "Create, read, update and delete users")
public class UserController {

    private final UserService userService;
    private final TaskService taskService;

    public UserController(UserService userService, TaskService taskService) {
        this.userService = userService;
        this.taskService = taskService;
    }

    @PostMapping
    @Operation(summary = "Create a user")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "User created; Location header points to it"),
            @ApiResponse(responseCode = "400", description = "Invalid input"),
            @ApiResponse(responseCode = "409", description = "Email already used")
    })
    public ResponseEntity<UserResponse> createUser(@Valid @RequestBody CreateUserRequest request) {
        UserResponse created = userService.createUser(request);

        // 201 Created + "Location: http://host/api/v1/users/{id}" is the REST convention for POST.
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @Operation(summary = "List users (paginated)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "A page of users"),
            @ApiResponse(responseCode = "400", description = "Unknown sort field")
    })
    public PageResponse<UserResponse> listUsers(
            @ParameterObject @PageableDefault(sort = "id", direction = Sort.Direction.ASC) Pageable pageable) {
        return userService.listUsers(pageable);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a user by id")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The user"),
            @ApiResponse(responseCode = "404", description = "User not found")
    })
    public UserResponse getUser(@PathVariable @Positive Long id) {
        return userService.getUser(id);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Replace a user's details", description = "Send the version from your last GET.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "User updated"),
            @ApiResponse(responseCode = "400", description = "Invalid input"),
            @ApiResponse(responseCode = "404", description = "User not found"),
            @ApiResponse(responseCode = "409", description = "Email already used, or version is out of date")
    })
    public UserResponse updateUser(@PathVariable @Positive Long id, @Valid @RequestBody UpdateUserRequest request) {
        return userService.updateUser(id, request);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a user", description = "Only users without tasks can be deleted.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "User deleted"),
            @ApiResponse(responseCode = "404", description = "User not found"),
            @ApiResponse(responseCode = "409", description = "User still has tasks")
    })
    public ResponseEntity<Void> deleteUser(@PathVariable @Positive Long id) {
        userService.deleteUser(id);
        return ResponseEntity.noContent().build(); // 204: success, nothing to return
    }

    @GetMapping("/{id}/tasks")
    @Operation(summary = "List the tasks of one user (paginated)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "A page of the user's tasks"),
            @ApiResponse(responseCode = "400", description = "Invalid status or sort field"),
            @ApiResponse(responseCode = "404", description = "User not found")
    })
    public PageResponse<TaskResponse> getTasksOfUser(
            @PathVariable @Positive Long id,
            @RequestParam(required = false) TaskStatus status,
            @ParameterObject @PageableDefault(sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return taskService.getTasksOfUser(id, status, pageable);
    }
}
