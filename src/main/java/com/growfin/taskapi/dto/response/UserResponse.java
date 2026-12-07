package com.growfin.taskapi.dto.response;

import java.time.Instant;

/** What the API returns for a user. The entity itself is never sent to clients. */
public record UserResponse(
        Long id,
        String name,
        String email,
        Long version,
        Instant createdAt,
        Instant updatedAt
) {
}
