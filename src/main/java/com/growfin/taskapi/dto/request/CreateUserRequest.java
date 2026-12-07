package com.growfin.taskapi.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /api/v1/users.
 * The annotations are checked by @Valid in the controller; a violation
 * becomes a 400 response listing every invalid field.
 */
public record CreateUserRequest(

        @Schema(example = "Asha Kumar")
        @NotBlank(message = "name is required")
        @Size(max = 100, message = "name must be at most 100 characters")
        String name,

        @Schema(example = "asha@example.com")
        @NotBlank(message = "email is required")
        @Email(message = "email must be a valid email address")
        @Size(max = 255, message = "email must be at most 255 characters")
        String email
) {
}
