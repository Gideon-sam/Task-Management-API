package com.growfin.task_management_api.dto.request;

import jakarta.validation.constraints.NotBlank;

// The username is the user's email address.
public record LoginRequest(
        @NotBlank(message = "Username must not be blank")
        String username,

        @NotBlank(message = "Password must not be blank")
        String password
) {
}
