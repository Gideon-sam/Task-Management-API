package com.growfin.task_management_api.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// PUT replaces both user fields.
public final class UpdateUserRequest {
    @JsonProperty("name")
    @NotBlank(message = "Name must not be blank")
    @Size(max = 100, message = "Name must be at most 100 characters")
    private final String name;

    @JsonProperty("email")
    @NotBlank(message = "Email must not be blank")
    @Email(message = "Email must be valid")
    @Pattern(regexp = "(?i)^[^\\s@]+@gmail\\.com$", message = "Only Gmail addresses are allowed")
    @Size(max = 254, message = "Email must be at most 254 characters")
    private final String email;

    public UpdateUserRequest(@JsonProperty("name") String name, @JsonProperty("email") String email) {
        this.name = name;
        this.email = email == null ? null : email.strip();
    }

    public String name() {
        return name;
    }

    public String email() {
        return email;
    }
}
