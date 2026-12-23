package com.purrprose.common;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;

/**
 * Envelope used by every endpoint, so the frontend can rely on one shape:
 * <pre>
 * { "success": true,  "data": {...},  "timestamp": "..." }
 * { "success": false, "error": { "code": "...", "message": "...", "fieldErrors": [...] }, "timestamp": "..." }
 * </pre>
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(boolean success, T data, ErrorBody error, Instant timestamp) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, data, null, Instant.now());
    }

    public static ApiResponse<Void> failure(String code, String message, List<FieldError> fieldErrors) {
        return new ApiResponse<>(false, null, new ErrorBody(code, message, fieldErrors), Instant.now());
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record ErrorBody(String code, String message, List<FieldError> fieldErrors) {
    }

    public record FieldError(String field, String message) {
    }
}
