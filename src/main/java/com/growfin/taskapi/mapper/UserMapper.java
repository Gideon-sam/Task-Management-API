package com.growfin.taskapi.mapper;

import com.growfin.taskapi.dto.response.UserResponse;
import com.growfin.taskapi.dto.response.UserSummary;
import com.growfin.taskapi.entity.User;

public final class UserMapper {

    private UserMapper() {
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
