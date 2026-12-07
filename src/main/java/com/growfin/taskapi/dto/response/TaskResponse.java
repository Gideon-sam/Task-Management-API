package com.growfin.taskapi.dto.response;

import com.growfin.taskapi.entity.TaskPriority;
import com.growfin.taskapi.entity.TaskStatus;

import java.time.Instant;
import java.time.LocalDate;

/** What the API returns for a task, including a short summary of its user. */
public record TaskResponse(
        Long id,
        String title,
        String description,
        TaskStatus status,
        TaskPriority priority,
        LocalDate dueDate,
        UserSummary user,
        Long version,
        Instant createdAt,
        Instant updatedAt
) {
}
