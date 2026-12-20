package com.growfin.task_management_api.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class UserRequest {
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

    // BCrypt uses at most 72 bytes of a password, so longer ones are refused rather than cut short.
    @JsonProperty("password")
    @NotBlank(message = "Password must not be blank")
    @Size(min = 8, max = 72, message = "Password must be 8 to 72 characters")
    private final String password;

    public UserRequest(@JsonProperty("name") String name, @JsonProperty("email") String email,
                       @JsonProperty("password") String password) {
        this.name = name;
        this.email = email == null ? null : email.strip();
        this.password = password;
    }

    public String name() {
        return name;
    }

    public String email() {
        return email;
    }

    public String password() {
        return password;
    }
}

