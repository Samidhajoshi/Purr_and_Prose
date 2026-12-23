package com.purrprose.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank @Email String email,
        @NotBlank @Size(max = 72) String password) {

    /** Trim before bean validation runs, so " Reader@Example.com " is accepted. */
    public LoginRequest {
        email = email == null ? null : email.trim();
    }
}
