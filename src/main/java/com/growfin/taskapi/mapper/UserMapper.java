package com.growfin.taskapi.mapper;

import com.growfin.taskapi.dto.response.UserResponse;
import com.growfin.taskapi.dto.response.UserSummary;
import com.growfin.taskapi.entity.User;

/**
 * Converts User entities into response DTOs.
 * Written by hand (no MapStruct) so every field mapping is visible and easy to debug.
 */
public final class UserMapper {

    private UserMapper() {
        // utility class: only static methods, never instantiated
    }

    public static UserResponse toResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getVersion(),
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }

    public static UserSummary toSummary(User user) {
        return new UserSummary(user.getId(), user.getName());
    }
}
