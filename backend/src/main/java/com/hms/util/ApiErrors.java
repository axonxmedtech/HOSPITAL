package com.hms.util;

import com.hms.dto.ApiResponse;
import com.hms.exception.ResourceNotFoundException;
import com.hms.exception.UnauthorizedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * Maps an exception caught at a controller boundary to a safe client response.
 *
 * Typed, developer-authored exceptions keep their (user-safe) message and a meaningful status:
 * IllegalArgumentException → 400, ResourceNotFoundException → 404, UnauthorizedException → 401.
 * Anything else is unexpected — its full detail is logged server-side and the client gets a
 * generic 500 with no stack trace, internal path or raw database message. This mirrors what
 * GlobalExceptionHandler does for uncaught exceptions, so controllers that catch broadly stay
 * consistent and never leak internals.
 */
public final class ApiErrors {

    private static final Logger log = LoggerFactory.getLogger(ApiErrors.class);

    private ApiErrors() {
    }

    public static ResponseEntity<Object> handle(Exception e) {
        // Same body as GlobalExceptionHandler (audit 2.4): {success:false, code, error, message, requestId}.
        if (e instanceof IllegalArgumentException) return body(com.hms.exception.ErrorCode.VALIDATION_ERROR, e.getMessage());
        if (e instanceof ResourceNotFoundException) return body(com.hms.exception.ErrorCode.RESOURCE_NOT_FOUND, e.getMessage());
        if (e instanceof UnauthorizedException) return body(com.hms.exception.ErrorCode.AUTHENTICATION_ERROR, e.getMessage());
        // A role refusal caught here used to fall through to the generic 500.
        if (e instanceof org.springframework.security.access.AccessDeniedException) {
            return body(com.hms.exception.ErrorCode.AUTHORIZATION_ERROR,
                    e.getMessage() == null ? "Access Denied" : e.getMessage());
        }
        if (e instanceof com.hms.exception.ConflictException) return body(com.hms.exception.ErrorCode.CONFLICT, e.getMessage());
        log.error("Unhandled error at controller boundary", e);
        return body(com.hms.exception.ErrorCode.UNEXPECTED_ERROR,
                "An unexpected error occurred. Please try again or contact support.");
    }

    private static ResponseEntity<Object> body(com.hms.exception.ErrorCode code, String message) {
        return ResponseEntity.status(code.status()).body(com.hms.dto.ApiErrorResponse.of(code, message,
                com.hms.filter.CorrelationIdFilter.currentId()));
    }
}
