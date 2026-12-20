package com.shiv.chat_bakend.dto.error;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path,
        List<String> errors
) {
    public static ApiErrorResponse of(int status, String error, String message, String path) {
        return new ApiErrorResponse(Instant.now(), status, error, message, path, null);
    }

    public static ApiErrorResponse of(int status, String error, String message, String path, List<String> errors) {
        List<String> safeErrors = (errors == null || errors.isEmpty()) ? null : List.copyOf(errors);
        return new ApiErrorResponse(Instant.now(), status, error, message, path, safeErrors);
    }
}
