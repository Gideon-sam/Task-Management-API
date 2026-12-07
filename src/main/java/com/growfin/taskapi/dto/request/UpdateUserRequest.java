package com.growfin.taskapi.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of PUT /api/v1/users/{id}. PUT replaces the whole resource, so every field is required.
 *
 * @param version the version the client last read. If someone else updated the
 *                user since then, the update is rejected with 409 instead of
 *                silently overwriting their change ("lost update" problem).
 */
public record UpdateUserRequest(

        @Schema(example = "Asha K")
        @NotBlank(message = "name is required")
        @Size(max = 100, message = "name must be at most 100 characters")
        String name,

        @Schema(example = "asha.k@example.com")
        @NotBlank(message = "email is required")
        @Email(message = "email must be a valid email address")
        @Size(max = 255, message = "email must be at most 255 characters")
        String email,

        @Schema(example = "0", description = "Version from the last GET; used for optimistic locking")
        @NotNull(message = "version is required")
        Long version
) {
}
