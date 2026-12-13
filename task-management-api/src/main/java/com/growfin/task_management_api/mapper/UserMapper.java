package com.growfin.task_management_api.mapper;

import com.growfin.task_management_api.dto.response.UserResponse;
import com.growfin.task_management_api.entity.User;

public final class UserMapper {
    private UserMapper() {
    }

    public static UserResponse toResponse(User user) {
        return new UserResponse(user.getId(), user.getName(), user.getEmail());
    }
}
