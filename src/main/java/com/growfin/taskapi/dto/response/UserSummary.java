package com.growfin.taskapi.dto.response;

/** The short form of a user shown inside a task ("assigned to"). */
public record UserSummary(
        Long id,
        String name
) {
}
