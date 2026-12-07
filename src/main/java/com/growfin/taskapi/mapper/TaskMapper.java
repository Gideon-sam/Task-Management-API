package com.growfin.taskapi.mapper;

import com.growfin.taskapi.dto.response.TaskResponse;
import com.growfin.taskapi.entity.Task;

/** Converts Task entities into response DTOs. */
public final class TaskMapper {

    private TaskMapper() {
    }

    public static TaskResponse toResponse(Task task) {
        return new TaskResponse(
                task.getId(),
                task.getTitle(),
                task.getDescription(),
                task.getStatus(),
                task.getPriority(),
                task.getDueDate(),
                UserMapper.toSummary(task.getUser()),
                task.getVersion(),
                task.getCreatedAt(),
                task.getUpdatedAt()
        );
    }
}
