package com.growfin.taskapi.dto.request;

import com.growfin.taskapi.entity.TaskStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** Body of PATCH /api/v1/tasks/{id}/status: change only the status. */
public record UpdateTaskStatusRequest(

        @Schema(example = "DONE")
        @NotNull(message = "status is required")
        TaskStatus status
) {
}
