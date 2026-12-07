package com.growfin.taskapi.dto.request;

import com.growfin.taskapi.entity.TaskPriority;
import com.growfin.taskapi.entity.TaskStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Body of POST /api/v1/tasks.
 * status and priority are optional and default to TODO and MEDIUM.
 */
public record CreateTaskRequest(

        @Schema(example = "Prepare sprint demo")
        @NotBlank(message = "title is required")
        @Size(max = 200, message = "title must be at most 200 characters")
        String title,

        @Schema(example = "Slides and a live walkthrough of the Task API")
        @Size(max = 2000, message = "description must be at most 2000 characters")
        String description,

        @Schema(example = "TODO", description = "Optional, defaults to TODO")
        TaskStatus status,

        @Schema(example = "HIGH", description = "Optional, defaults to MEDIUM")
        TaskPriority priority,

        @Schema(example = "2026-12-31")
        @FutureOrPresent(message = "dueDate cannot be in the past")
        LocalDate dueDate,

        @Schema(example = "1", description = "Id of the user the task is assigned to")
        @NotNull(message = "userId is required")
        @Positive(message = "userId must be a positive number")
        Long userId
) {
}
