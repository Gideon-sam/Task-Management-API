package com.growfin.taskapi.dto.response;

import java.time.Instant;

public record UserResponse(
        Long id,
        String name,
        String email,
        Long version,
        Instant createdAt,
        Instant updatedAt
) {
}
