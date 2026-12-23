package com.purrprose.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.List;

/**
 * Typed, validated application settings (bound from the {@code app.*} keys).
 * Startup fails fast if a required secret is missing.
 */
@Validated
@ConfigurationProperties(prefix = "app")
public record AppProperties(@Valid Jwt jwt, @Valid Cors cors, @Valid MlService mlService, @Valid Throttle throttle) {

    public record Jwt(
            @NotBlank(message = "JWT_SECRET must be set") String secret,
            @Min(5) long expirationMinutes,
            @NotBlank String issuer) {
    }

    public record Cors(@NotEmpty List<String> allowedOrigins) {
    }

    public record MlService(@NotBlank String baseUrl, String apiKey) {
    }

    /** Limits for the public auth endpoints, per fixed window (see AuthThrottle). */
    public record Throttle(
            @Min(1) long windowMinutes,
            @Min(1) int loginFailuresPerAccount,
            @Min(1) int loginFailuresPerIp,
            @Min(1) int registrationsPerIp) {
    }
}
