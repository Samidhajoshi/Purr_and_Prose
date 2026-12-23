package com.purrprose.auth.dto;

import com.purrprose.user.dto.UserDto;

import java.time.Instant;

public record AuthResponse(String token, String tokenType, Instant expiresAt, UserDto user) {

    public AuthResponse(String token, Instant expiresAt, UserDto user) {
        this(token, "Bearer", expiresAt, user);
    }
}
