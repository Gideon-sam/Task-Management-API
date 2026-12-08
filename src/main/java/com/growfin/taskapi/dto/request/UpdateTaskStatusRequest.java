package com.growfin.taskapi.dto.request;

import com.growfin.taskapi.entity.TaskStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record UpdateTaskStatusRequest(

        @Schema(example = "DONE")
        @NotNull(message = "status is required")
        TaskStatus status
) {
}
