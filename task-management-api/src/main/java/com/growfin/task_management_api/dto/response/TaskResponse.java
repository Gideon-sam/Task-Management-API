package com.growfin.task_management_api.dto.response;

import com.growfin.task_management_api.enums.TaskPriority;
import com.growfin.task_management_api.enums.TaskStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record TaskResponse(
        Long id,
        String title,
        String description,
        LocalDate dueDate,
        TaskStatus status,
        TaskPriority priority,
        Long assignedUserId,
        String assignedUserName,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
