package com.purrprose.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Email @Size(max = 255) String email,

        // BCrypt only uses the first 72 bytes, so cap the length to avoid silent truncation.
        @NotBlank
        @Size(min = 8, max = 72, message = "must be 8–72 characters")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).*$", message = "must contain at least one letter and one number")
        String password,

        @NotBlank @Size(min = 1, max = 80) String displayName) {

    /** Trim before bean validation runs, so " Reader@Example.com " is accepted. */
    public RegisterRequest {
        email = email == null ? null : email.trim();
    }
}
