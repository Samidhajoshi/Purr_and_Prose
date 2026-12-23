package com.purrprose.user.dto;

import com.purrprose.user.User;

import java.time.Instant;

/** Public view of a user. Never exposes the password hash. */
public record UserDto(Long id, String email, String displayName, String role,
                      boolean onboardingCompleted, Instant memberSince) {

    public static UserDto from(User u) {
        return new UserDto(u.getId(), u.getEmail(), u.getDisplayName(), u.getRole().name(),
                u.isOnboardingCompleted(), u.getCreatedAt());
    }
}
