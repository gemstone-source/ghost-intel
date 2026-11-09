package com.sentinel.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;

/**
 * Standardized error response DTO for all API error responses.
 * Provides a consistent structure with error code, message, timestamp,
 * optional request path, and optional field-level validation errors.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(
    String error,
    String message,
    Instant timestamp,
    String path,
    List<FieldError> fieldErrors
) {

    /**
     * Create a simple error response without field errors.
     */
    public static ErrorResponse of(String error, String message, String path) {
        return new ErrorResponse(error, message, Instant.now(), path, null);
    }

    /**
     * Create an error response with field-level validation errors.
     */
    public static ErrorResponse withFieldErrors(String error, String message,
                                                 String path, List<FieldError> fieldErrors) {
        return new ErrorResponse(error, message, Instant.now(), path, fieldErrors);
    }

    /**
     * Represents a single field validation error.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record FieldError(String field, String message, Object rejectedValue) {}
}