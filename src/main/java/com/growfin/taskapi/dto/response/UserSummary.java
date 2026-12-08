package com.growfin.taskapi.dto.response;

/** The user a task is assigned to, as shown inside a {@link TaskResponse}. */
public record UserSummary(
        Long id,
        String name
) {
}
