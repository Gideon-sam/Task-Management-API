package com.growfin.task_management_api.dto.request;

import com.growfin.task_management_api.enums.TaskPriority;
import com.growfin.task_management_api.enums.TaskStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

// PUT replaces all editable task fields. Past due dates are allowed.
public record UpdateTaskRequest(
        @NotBlank(message = "Title must not be blank")
        @Size(max = 200, message = "Title must be at most 200 characters")
        String title,

        @Size(max = 5000, message = "Description must be at most 5000 characters")
        String description,

        @NotNull(message = "Status is required")
        TaskStatus status,

        @NotNull(message = "Priority is required")
        TaskPriority priority,

        @NotNull(message = "Due date is required")
        LocalDate dueDate,

        @NotNull(message = "Assigned user ID is required")
        @Positive(message = "Assigned user ID must be positive")
        Long assignedUserId
) {
}
