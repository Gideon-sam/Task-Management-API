package com.growfin.taskapi.exception;

import com.growfin.taskapi.exception.ErrorResponse.FieldErrorDetail;
import com.growfin.taskapi.filter.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import tools.jackson.databind.exc.InvalidFormatException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Turns every exception into the same JSON error body, with the right HTTP status.
 * <p>
 * How it works: when a controller or service throws an exception, Spring looks for
 * the @ExceptionHandler method below that matches the exception type, and sends
 * what that method returns. So the rest of the code never builds error responses:
 * it just throws.
 * <pre>
 *  400 Bad Request         invalid body field, broken JSON, wrong value in the URL, bad sort field
 *  404 Not Found           the user/task id doesn't exist, or the URL doesn't exist
 *  405 Method Not Allowed  e.g. PATCH /api/v1/users
 *  409 Conflict            email already used, old version, user still has tasks
 *  415 Unsupported Media   the body is not sent as JSON
 *  503 Unavailable         the database is down
 *  500 Internal Error      a bug (details go to the log only)
 * </pre>
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // ---------------------------------------------------------------------
    // Our own exceptions (404 not found, 409 conflicts, 400 bad sort field)
    // ---------------------------------------------------------------------

    /** Every exception that extends ApiException already knows its status and error code. */
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> handleApiException(ApiException ex, HttpServletRequest request) {
        return buildError(ex.getStatus(), ex.getErrorCode(), ex.getMessage(), request);
    }

    // ---------------------------------------------------------------------
    // 400 Bad Request
    // ---------------------------------------------------------------------

    /** @Valid failed on the request body. We list EVERY invalid field, not just the first one. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleInvalidBody(MethodArgumentNotValidException ex,
                                                           HttpServletRequest request) {
        List<FieldErrorDetail> fieldErrors = new ArrayList<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.add(new FieldErrorDetail(error.getField(), error.getDefaultMessage()));
        }
        String message = "Request has " + fieldErrors.size() + " invalid field(s)";
        return buildError(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, message, request, fieldErrors);
    }

    /** The body is not valid JSON, or a field has an impossible value such as "status": "FINISHED". */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadableBody(HttpMessageNotReadableException ex,
                                                              HttpServletRequest request) {
        String message = "Request body is missing or is not valid JSON";

        // If the JSON is fine but one value is wrong, name the field (and the allowed values).
        if (ex.getCause() instanceof InvalidFormatException badValue && !badValue.getPath().isEmpty()) {
            String field = badValue.getPath().get(badValue.getPath().size() - 1).getPropertyName();
            message = "Invalid value '" + badValue.getValue() + "' for field '" + field + "'"
                    + allowedValues(badValue.getTargetType());
        }
        return buildError(HttpStatus.BAD_REQUEST, ErrorCode.MALFORMED_REQUEST, message, request);
    }

    /** A value in the URL has the wrong type, e.g. /api/v1/tasks/abc or ?status=FINISHED. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleWrongUrlValue(MethodArgumentTypeMismatchException ex,
                                                             HttpServletRequest request) {
        String message = "Invalid value '" + ex.getValue() + "' for parameter '" + ex.getName() + "'"
                + allowedValues(ex.getRequiredType());
        return buildError(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_PARAMETER, message, request);
    }

    // ---------------------------------------------------------------------
    // 404 / 405 / 415: wrong URL, wrong HTTP method, body not JSON
    // ---------------------------------------------------------------------

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleUnknownUrl(NoResourceFoundException ex, HttpServletRequest request) {
        String message = "No endpoint " + request.getMethod() + " " + request.getRequestURI();
        return buildError(HttpStatus.NOT_FOUND, ErrorCode.ENDPOINT_NOT_FOUND, message, request);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleWrongMethod(HttpRequestMethodNotSupportedException ex,
                                                           HttpServletRequest request) {
        String allowed = String.join(", ", ex.getSupportedMethods());
        String message = "Method " + ex.getMethod() + " is not allowed here. Allowed: " + allowed;
        ErrorResponse body = buildError(HttpStatus.METHOD_NOT_ALLOWED, ErrorCode.METHOD_NOT_ALLOWED, message, request)
                .getBody();
        // The HTTP standard says a 405 must list the allowed methods in the "Allow" header.
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).header(HttpHeaders.ALLOW, allowed).body(body);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleNotJson(HttpMediaTypeNotSupportedException ex,
                                                       HttpServletRequest request) {
        String message = "Content-Type '" + ex.getContentType() + "' is not supported. Use 'application/json'";
        return buildError(HttpStatus.UNSUPPORTED_MEDIA_TYPE, ErrorCode.UNSUPPORTED_MEDIA_TYPE, message, request);
    }

    // ---------------------------------------------------------------------
    // 409 Conflict: safety nets when two requests change the same data at the same moment
    // ---------------------------------------------------------------------

    /** Two requests updated the same row at the same moment; @Version stopped the second one. */
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<ErrorResponse> handleConcurrentUpdate(ObjectOptimisticLockingFailureException ex,
                                                                HttpServletRequest request) {
        String message = "Someone else changed this at the same moment. Fetch it again and retry.";
        return buildError(HttpStatus.CONFLICT, ErrorCode.VERSION_CONFLICT, message, request);
    }

    /** A database rule (unique email, foreign key) blocked the change. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDatabaseRule(DataIntegrityViolationException ex,
                                                            HttpServletRequest request) {
        // The real database message can show table names, so it goes to the log only.
        log.warn("Database rule violated: {}", ex.getMostSpecificCause().getMessage());
        String message = "The request conflicts with existing data";
        return buildError(HttpStatus.CONFLICT, ErrorCode.DATA_INTEGRITY_VIOLATION, message, request);
    }

    // ---------------------------------------------------------------------
    // 503: the database is down  /  500: anything else is a bug
    // ---------------------------------------------------------------------

    /** Not our bug and not the client's fault: the database can't be reached. "Try again later." */
    @ExceptionHandler({CannotCreateTransactionException.class, DataAccessResourceFailureException.class})
    public ResponseEntity<ErrorResponse> handleDatabaseDown(Exception ex, HttpServletRequest request) {
        log.error("Database unavailable: {}", ex.getMessage());
        String message = "The service is temporarily unavailable. Please retry in a few seconds.";
        return buildError(HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.SERVICE_UNAVAILABLE, message, request);
    }

    /** Last line of defence. The stack trace goes to the log; the client never sees internal details. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("Unexpected error", ex);
        String message = "An unexpected error occurred. Quote requestId "
                + MDC.get(RequestIdFilter.MDC_KEY) + " when reporting this problem.";
        return buildError(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_ERROR, message, request);
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private ResponseEntity<ErrorResponse> buildError(HttpStatus status, ErrorCode code, String message,
                                                     HttpServletRequest request) {
        return buildError(status, code, message, request, List.of());
    }

    /** Builds the error body (same shape for every error) and logs one line about it. */
    private ResponseEntity<ErrorResponse> buildError(HttpStatus status, ErrorCode code, String message,
                                                     HttpServletRequest request, List<FieldErrorDetail> fieldErrors) {
        log.warn("{} {} -> {} {}", request.getMethod(), request.getRequestURI(), status.value(), message);

        ErrorResponse body = new ErrorResponse(
                Instant.now(),
                status.value(),
                status.getReasonPhrase(),
                code,
                message,
                request.getRequestURI(),
                MDC.get(RequestIdFilter.MDC_KEY), // the same id is in the logs and the X-Request-Id header
                fieldErrors);
        return ResponseEntity.status(status).body(body);
    }

    /** For enums, returns a hint like ". Allowed values: [LOW, MEDIUM, HIGH]". */
    private static String allowedValues(Class<?> type) {
        if (type != null && type.isEnum()) {
            return ". Allowed values: " + Arrays.toString(type.getEnumConstants());
        }
        return "";
    }
}
