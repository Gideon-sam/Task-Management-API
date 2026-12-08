package com.growfin.taskapi.dto.request;

import com.growfin.taskapi.entity.TaskPriority;
import com.growfin.taskapi.entity.TaskStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Full replacement of a task. Unlike {@link CreateTaskRequest}, a past due date is
 * accepted so that overdue tasks can still be edited.
 */
public record UpdateTaskRequest(

        @Schema(example = "Prepare sprint demo (final)")
        @NotBlank(message = "title is required")
        @Size(max = 200, message = "title must be at most 200 characters")
        String title,

        @Schema(example = "Slides, live walkthrough and Q&A")
        @Size(max = 2000, message = "description must be at most 2000 characters")
        String description,

        @Schema(example = "IN_PROGRESS")
        @NotNull(message = "status is required")
        TaskStatus status,

        @Schema(example = "HIGH")
        @NotNull(message = "priority is required")
        TaskPriority priority,

        @Schema(example = "2026-12-31")
        LocalDate dueDate,

        @Schema(example = "1", description = "Id of the user the task is assigned to (can be changed to reassign)")
        @NotNull(message = "userId is required")
        @Positive(message = "userId must be a positive number")
        Long userId,

        @Schema(example = "0", description = "Version from the last GET; used for optimistic locking")
        @NotNull(message = "version is required")
        Long version
) {
}
