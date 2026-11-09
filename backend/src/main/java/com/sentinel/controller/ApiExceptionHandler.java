package com.sentinel.controller;

import com.sentinel.model.dto.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.List;

/**
 * Centralized API exception handler that maps exceptions to structured
 * {@link ErrorResponse} payloads with appropriate HTTP status codes.
 *
 * <p>Handler priority (most specific first):
 * <ol>
 *   <li>Missing request parameters → 400 Bad Request</li>
 *   <li>Type mismatch (e.g. "abc" for int param) → 400 Bad Request</li>
 *   <li>Illegal argument (business validation) → 400 Bad Request</li>
 *   <li>Illegal state (conflict/precondition) → 409 Conflict</li>
 *   <li>Security exception → 401 Unauthorized</li>
 *   <li>No resource found → 404 Not Found</li>
 *   <li>Runtime exception → 500 Internal Server Error (logged at ERROR)</li>
 *   <li>Catch-all Exception → 500 Internal Server Error (generic message)</li>
 * </ol>
 */
@ControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    /**
     * Handle missing required request parameters (e.g. @RequestParam without defaultValue).
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorResponse> handleMissingParam(
            MissingServletRequestParameterException ex, HttpServletRequest request) {
        log.debug("Missing request parameter: {}", ex.getParameterName());
        ErrorResponse body = ErrorResponse.of(
            "BAD_REQUEST",
            "Required request parameter '" + ex.getParameterName() + "' is not present",
            request.getRequestURI()
        );
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    /**
     * Handle type mismatch (e.g. passing "abc" for an int parameter).
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        log.debug("Type mismatch for parameter '{}': value='{}', required type={}",
            ex.getName(), ex.getValue(), ex.getRequiredType() != null ? ex.getRequiredType().getSimpleName() : "unknown");

        String requiredType = ex.getRequiredType() != null ? ex.getRequiredType().getSimpleName() : "unknown";
        String message = String.format("Parameter '%s' should be of type %s but received value '%s'",
            ex.getName(), requiredType, ex.getValue());

        ErrorResponse body = ErrorResponse.of("BAD_REQUEST", message, request.getRequestURI());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    /**
     * Handle business validation errors thrown with IllegalArgumentException.
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> handleBadRequest(
            IllegalArgumentException ex, HttpServletRequest request) {
        log.debug("Bad request: {}", ex.getMessage());
        ErrorResponse body = ErrorResponse.of("BAD_REQUEST", ex.getMessage(), request.getRequestURI());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    /**
     * Handle conflict/precondition failures thrown with IllegalStateException.
     */
    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ErrorResponse> handleConflict(
            IllegalStateException ex, HttpServletRequest request) {
        log.debug("Conflict: {}", ex.getMessage());
        ErrorResponse body = ErrorResponse.of("CONFLICT", ex.getMessage(), request.getRequestURI());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(body);
    }

    /**
     * Handle authorization failures thrown with SecurityException.
     */
    @ExceptionHandler(SecurityException.class)
    public ResponseEntity<ErrorResponse> handleUnauthorized(
            SecurityException ex, HttpServletRequest request) {
        log.warn("Unauthorized access attempt: {}", ex.getMessage());
        ErrorResponse body = ErrorResponse.of("UNAUTHORIZED", ex.getMessage(), request.getRequestURI());
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(body);
    }

    /**
     * Handle 404 for unknown API routes.
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(
            NoResourceFoundException ex, HttpServletRequest request) {
        log.debug("Resource not found: {}", request.getRequestURI());
        ErrorResponse body = ErrorResponse.of("NOT_FOUND", "The requested resource was not found", request.getRequestURI());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(body);
    }

    /**
     * Handle uncaught RuntimeExceptions. These are logged at ERROR level
     * since they represent unexpected server failures.
     */
    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<ErrorResponse> handleGenericRuntime(
            RuntimeException ex, HttpServletRequest request) {
        log.error("Unhandled runtime exception for {}: {}", request.getRequestURI(), ex.getMessage(), ex);
        ErrorResponse body = ErrorResponse.of(
            "INTERNAL_SERVER_ERROR", "An internal server error occurred", request.getRequestURI());
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
    }

    /**
     * Catch-all for any other exception type. Returns a generic message
     * without leaking internal details. Logged at ERROR with stack trace.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleAll(
            Exception ex, HttpServletRequest request) {
        log.error("Unexpected exception for {}: {}", request.getRequestURI(), ex.getMessage(), ex);
        ErrorResponse body = ErrorResponse.of(
            "INTERNAL_SERVER_ERROR", "An unexpected error occurred", request.getRequestURI());
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
    }
}