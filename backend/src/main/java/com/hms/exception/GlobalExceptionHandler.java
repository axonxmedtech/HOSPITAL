package com.hms.exception;

import com.hms.dto.ApiErrorResponse;
import com.hms.dto.ApiResponse;
import com.hms.filter.CorrelationIdFilter;
import jakarta.validation.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * GlobalExceptionHandler - Centralized exception handling
 *
 * This class handles exceptions across the application to ensure:
 * 1. Consistent error response format
 * 2. No stack traces exposed to client
 * 3. Proper HTTP status codes
 *
 * @author HMS Team
 * @version Phase-1
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * The canonical error body, for handlers that have been moved onto it.
     *
     * <p>Every handler answers with it (audit 2.4, owner-approved 2026-12-03): one shape for
     * every error -- {success:false, code, error, message, requestId, errors?}. It is a superset
     * of the older ApiResponse shape (success and error keep their meaning), so a client reading
     * data.error is unaffected.
     */
    private static ResponseEntity<ApiErrorResponse> respond(ErrorCode code, String message) {
        return ResponseEntity.status(code.status())
                .body(ApiErrorResponse.of(code, message, CorrelationIdFilter.currentId()));
    }

    /**
     * Handle ResourceNotFoundException — 404 Not Found
     */
    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleNotFound(ResourceNotFoundException ex) {
        return respond(ErrorCode.RESOURCE_NOT_FOUND, ex.getMessage());
    }

    /**
     * Handle UnauthorizedException — 401 Unauthorized
     */
    @ExceptionHandler(UnauthorizedException.class)
    public ResponseEntity<ApiErrorResponse> handleUnauthorized(UnauthorizedException ex) {
        return respond(ErrorCode.AUTHENTICATION_ERROR, ex.getMessage());
    }

    /** A plan limit was reached: refused, with the upgrade contact in the message. */
    @ExceptionHandler(PlanLimitReachedException.class)
    public ResponseEntity<ApiErrorResponse> handlePlanLimit(PlanLimitReachedException ex) {
        return respond(ErrorCode.AUTHORIZATION_ERROR, ex.getMessage());
    }

    /**
     * Handle an authenticated caller's explicit permission refusal without turning an expected
     * policy decision into the catch-all 500 response.
     */
    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<ApiErrorResponse> handleForbidden(ForbiddenException ex) {
        return respond(ErrorCode.AUTHORIZATION_ERROR, ex.getMessage());
    }

    /**
     * Handle IllegalArgumentException — 400 Bad Request
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiErrorResponse> handleIllegalArgument(IllegalArgumentException ex) {
        return respond(ErrorCode.VALIDATION_ERROR, ex.getMessage());
    }

    /**
     * Handle AccessDeniedException — 403 Forbidden
     */
    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handleAccessDeniedException(
            org.springframework.security.access.AccessDeniedException ex) {
        String message = ex.getMessage() == null ? "Access Denied" : ex.getMessage();
        return respond(ErrorCode.AUTHORIZATION_ERROR, message);
    }

    /**
     * Handle Validation Exceptions (e.g. @Valid failures) — 400 Bad Request
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidationExceptions(MethodArgumentNotValidException ex) {
        Map<String, String> errors = ex.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.toMap(
                        fe -> fe.getField(),
                        fe -> fe.getDefaultMessage(),
                        (a, b) -> a));
        return fieldErrors(errors);
    }

    /**
     * Handle ConstraintViolationException — 400 Bad Request
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleConstraintViolation(ConstraintViolationException ex) {
        Map<String, String> errors = ex.getConstraintViolations().stream()
                .collect(Collectors.toMap(
                        cv -> cv.getPropertyPath().toString(),
                        cv -> cv.getMessage(),
                        (a, b) -> a));
        return fieldErrors(errors);
    }

    /**
     * Field-level validation: the per-field messages stay under {@code errors}, and {@code error}
     * carries the first of them, so a screen that shows data.error shows the actual problem
     * (it used to have no {@code error} at all).
     */
    private static ResponseEntity<ApiErrorResponse> fieldErrors(Map<String, String> errors) {
        String first = errors.values().stream().filter(v -> v != null && !v.isBlank()).findFirst()
                .orElse("Some fields are invalid");
        return ResponseEntity.status(ErrorCode.VALIDATION_ERROR.status())
                .body(ApiErrorResponse.of(ErrorCode.VALIDATION_ERROR, first, errors, CorrelationIdFilter.currentId()));
    }

    /**
     * Handle a request to a URL that maps to no handler — 404 Not Found.
     * Without this, an unknown path falls through to the catch-all below and is reported
     * as a 500 and logged at ERROR, so every typo'd URL and every drive-by scanner request
     * looks like a server crash.
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleNoResourceFound() {
        return respond(ErrorCode.RESOURCE_NOT_FOUND, "Not found");
    }

    /**
     * Handle a path variable or request param of the wrong type — 400 Bad Request.
     * e.g. a UUID supplied where a numeric id is declared. The caller sent a malformed
     * value, so this is a client fault, not a server fault.
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return respond(ErrorCode.VALIDATION_ERROR, "Invalid value for '" + ex.getName() + "'");
    }

    /**
     * Handle an unreadable/malformed request body (e.g. invalid JSON, or a JSON object
     * where an array is expected) — 400 Bad Request. The caller sent a body the endpoint
     * cannot parse, which is a client fault; without this it surfaced as a 500.
     */
    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleUnreadableBody() {
        return respond(ErrorCode.VALIDATION_ERROR, "Malformed or unreadable request body");
    }

    /**
     * Handle a missing required query/form parameter — 400 Bad Request.
     * The caller omitted something required, so this is a client fault; without this it
     * fell through to the catch-all and was reported as a 500 logged at ERROR.
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiErrorResponse> handleMissingParam(MissingServletRequestParameterException ex) {
        return respond(ErrorCode.VALIDATION_ERROR, "Missing required parameter '" + ex.getParameterName() + "'");
    }

    /**
     * Handle a request whose HTTP method the endpoint does not support — 405 Method Not
     * Allowed. e.g. POSTing to a PUT-only route. A client using the wrong verb is not a
     * server fault; without this it was reported as a 500.
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiErrorResponse> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
        return respond(ErrorCode.METHOD_NOT_ALLOWED, "Method " + ex.getMethod() + " not supported for this endpoint");
    }

    /**
     * Handle ResponseStatusException — preserve status code and message.
     */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiErrorResponse> handleResponseStatusException(ResponseStatusException ex) {
        String msg = ex.getReason() != null ? ex.getReason() : ex.getMessage();
        int code = ex.getStatusCode().value();
        ErrorCode mapped = switch (code) {
            case 400 -> ErrorCode.VALIDATION_ERROR;
            case 401 -> ErrorCode.AUTHENTICATION_ERROR;
            case 403 -> ErrorCode.AUTHORIZATION_ERROR;
            case 404 -> ErrorCode.RESOURCE_NOT_FOUND;
            case 409 -> ErrorCode.CONFLICT;
            case 413 -> ErrorCode.PAYLOAD_TOO_LARGE;
            case 429 -> ErrorCode.RATE_LIMITED;
            default -> null;
        };
        if (mapped != null) {
            return respond(mapped, msg);
        }
        return ResponseEntity.status(ex.getStatusCode())
                .body(ApiErrorResponse.of(ErrorCode.UNEXPECTED_ERROR, msg, CorrelationIdFilter.currentId()));
    }

    /**
     * Handle unexpected RuntimeException — 500 Internal Server Error.
     * Auth and business failures must be thrown as typed exceptions (UnauthorizedException,
     * ResourceNotFoundException, IllegalArgumentException) so they reach their specific
     * handlers above. A bare RuntimeException reaching here means something unhandled
     * broke — that is a server fault, not a client fault.
     */
    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<ApiErrorResponse> handleRuntimeException(RuntimeException ex) {
        log.error("Unhandled RuntimeException at request boundary", ex);
        return respond(ErrorCode.UNEXPECTED_ERROR, "An unexpected error occurred. Please contact support.");
    }

    /**
     * Handle all other unhandled exceptions — 500 Internal Server Error
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleGeneralException(Exception ex) {
        log.error("Unhandled Exception at request boundary", ex);
        return respond(ErrorCode.UNEXPECTED_ERROR, "An unexpected error occurred. Please contact support.");
    }
    // -- 409 ---------------------------------------------------------------------

    /** A second open visit for the same patient: says where the open one is. */
    @ExceptionHandler(ActiveEncounterConflictException.class)
    public ResponseEntity<ApiErrorResponse> handleActiveEncounter(ActiveEncounterConflictException ex) {
        return ResponseEntity.status(ErrorCode.CONFLICT.status())
                .body(new ApiErrorResponse(false, ErrorCode.CONFLICT, ex.getMessage(), ex.getMessage(),
                        ex.getEncounter(), null, CorrelationIdFilter.currentId(), null));
    }

    /**
     * A business precondition that has changed under the caller: the bed was taken, the
     * theatre is already running another case. The message is ours, so it is shown as-is.
     *
     * <p>Without this the exception fell through to the catch-all as a 500, telling the caller
     * a server fault when the truth is that someone else got there first.
     */
    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ApiErrorResponse> handleConflict(ConflictException ex) {
        return respond(ErrorCode.CONFLICT, ex.getMessage());
    }

    /**
     * A registration collided with an existing active patient on the same phone number.
     *
     * <p>Answered as a 409 like any other conflict, but carrying the matched patients so the
     * caller can offer the only two sensible choices: use one of them, or declare the new
     * registration a different person who shares the number. Registered above the generic
     * DataIntegrityViolation handler because it is the specific case and must win.
     */
    @ExceptionHandler(DuplicatePhoneConflictException.class)
    public ResponseEntity<ApiErrorResponse> handleDuplicatePhone(DuplicatePhoneConflictException ex) {
        return ResponseEntity.status(ErrorCode.CONFLICT.status())
                .body(ApiErrorResponse.ofConflicts(ErrorCode.CONFLICT, ex.getMessage(),
                        ex.getConflicts(), CorrelationIdFilter.currentId()));
    }

    /**
     * A database constraint rejected an otherwise well-formed request. Constraint names and SQL
     * fragments are deployment details, so keep them out of the public response while preserving
     * the retryable conflict semantics callers already use for business preconditions.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleDataIntegrityViolation(DataIntegrityViolationException ex) {
        log.warn("Database constraint rejected request: {}", ex.getMostSpecificCause().getClass().getSimpleName());
        return respond(ErrorCode.CONFLICT, "The requested change conflicts with existing data");
    }

}
