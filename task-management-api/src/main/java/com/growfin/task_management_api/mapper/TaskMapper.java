package com.growfin.task_management_api.mapper;

import com.growfin.task_management_api.dto.response.TaskResponse;
import com.growfin.task_management_api.entity.Task;
import com.growfin.task_management_api.entity.User;

public final class TaskMapper {
    private TaskMapper() {
    }

    public static TaskResponse toResponse(Task task) {
        User assignee = task.getAssignedTo();
        return new TaskResponse(
                task.getId(),
                task.getTitle(),
                task.getDescription(),
                task.getDueDate(),
                task.getStatus(),
                task.getPriority(),
                assignee.getId(),
                assignee.getName(),
                task.getCreatedAt(),
                task.getUpdatedAt()
        );
    }
}
