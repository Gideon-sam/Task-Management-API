package com.growfin.taskapi.exception;

import com.growfin.taskapi.exception.ErrorResponse.FieldErrorDetail;
import com.growfin.taskapi.filter.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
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
 * Catches every exception and turns it into the same JSON error body.
 * <p>
 * How it works: when a controller or service throws an exception, Spring
 * finds the @ExceptionHandler method below for that exception type and
 * returns its response. So services never build error responses; they
 * just "throw new ResourceNotFoundException(...)".
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // =====================================================================
    // 1. Our own exceptions (thrown by the services)
    // =====================================================================

    /** 404: the user or task id does not exist. */
    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(ResourceNotFoundException ex, HttpServletRequest request) {
        return buildError(HttpStatus.NOT_FOUND, ErrorCode.RESOURCE_NOT_FOUND, ex.getMessage(), request);
    }

    /** 409: the email is already used. */
    @ExceptionHandler(DuplicateResourceException.class)
    public ResponseEntity<ErrorResponse> handleDuplicate(DuplicateResourceException ex, HttpServletRequest request) {
        return buildError(HttpStatus.CONFLICT, ErrorCode.DUPLICATE_RESOURCE, ex.getMessage(), request);
    }

    /** 409: the client sent an old version. */
    @ExceptionHandler(VersionConflictException.class)
    public ResponseEntity<ErrorResponse> handleVersionConflict(VersionConflictException ex, HttpServletRequest request) {
        return buildError(HttpStatus.CONFLICT, ErrorCode.VERSION_CONFLICT, ex.getMessage(), request);
    }

    /** 409: the user still has tasks, so it can't be deleted. */
    @ExceptionHandler(ResourceInUseException.class)
    public ResponseEntity<ErrorResponse> handleInUse(ResourceInUseException ex, HttpServletRequest request) {
        return buildError(HttpStatus.CONFLICT, ErrorCode.RESOURCE_IN_USE, ex.getMessage(), request);
    }

    /** 400: e.g. sorting by a field that is not allowed. */
    @ExceptionHandler(InvalidRequestException.class)
    public ResponseEntity<ErrorResponse> handleInvalidRequest(InvalidRequestException ex, HttpServletRequest request) {
        return buildError(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_PARAMETER, ex.getMessage(), request);
    }

    // =====================================================================
    // 2. Bad input (400 Bad Request)
    // =====================================================================

    /** 400: @Valid found broken rules in the body. We list EVERY invalid field. */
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

    /** 400: the body is not valid JSON, or has an impossible value like "status": "FINISHED". */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadableBody(HttpMessageNotReadableException ex,
                                                              HttpServletRequest request) {
        String message = "Request body is missing or is not valid JSON";

        // The JSON is fine, but one value can't be converted (e.g. an unknown status).
        if (ex.getCause() instanceof InvalidFormatException badValue) {
            message = "Invalid value '" + badValue.getValue() + "'" + allowedValues(badValue.getTargetType());
        }
        return buildError(HttpStatus.BAD_REQUEST, ErrorCode.MALFORMED_REQUEST, message, request);
    }

    /** 400: a value in the URL has the wrong type, e.g. /api/v1/tasks/abc or ?status=FINISHED. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleWrongUrlValue(MethodArgumentTypeMismatchException ex,
                                                             HttpServletRequest request) {
        String message = "Invalid value '" + ex.getValue() + "' for parameter '" + ex.getName() + "'"
                + allowedValues(ex.getRequiredType());
        return buildError(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_PARAMETER, message, request);
    }

    // =====================================================================
    // 3. Wrong URL, wrong HTTP method, body is not JSON (404, 405, 415)
    // =====================================================================

    /** 404: the URL does not exist, e.g. /api/v1/projects. */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleUnknownUrl(NoResourceFoundException ex, HttpServletRequest request) {
        String message = "No endpoint " + request.getMethod() + " " + request.getRequestURI();
        return buildError(HttpStatus.NOT_FOUND, ErrorCode.ENDPOINT_NOT_FOUND, message, request);
    }

    /** 405: e.g. PATCH /api/v1/users. The message lists the methods that are allowed. */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleWrongMethod(HttpRequestMethodNotSupportedException ex,
                                                           HttpServletRequest request) {
        String message = "Method " + ex.getMethod() + " is not allowed here. Allowed: "
                + Arrays.toString(ex.getSupportedMethods());
        return buildError(HttpStatus.METHOD_NOT_ALLOWED, ErrorCode.METHOD_NOT_ALLOWED, message, request);
    }

    /** 415: the body was not sent as JSON. */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleNotJson(HttpMediaTypeNotSupportedException ex,
                                                       HttpServletRequest request) {
        String message = "Content-Type '" + ex.getContentType() + "' is not supported. Use 'application/json'";
        return buildError(HttpStatus.UNSUPPORTED_MEDIA_TYPE, ErrorCode.UNSUPPORTED_MEDIA_TYPE, message, request);
    }

    // =====================================================================
    // 4. Database problems (409, 503)
    // =====================================================================

    /** 409: two requests changed the same row at the same moment; @Version stopped the second one. */
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<ErrorResponse> handleSameMomentUpdate(ObjectOptimisticLockingFailureException ex,
                                                                HttpServletRequest request) {
        String message = "Someone else changed this at the same moment. Get it again and retry.";
        return buildError(HttpStatus.CONFLICT, ErrorCode.VERSION_CONFLICT, message, request);
    }

    /** 409: a database rule (unique email, foreign key) blocked the change. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDatabaseRule(DataIntegrityViolationException ex,
                                                            HttpServletRequest request) {
        // The real database message can show table names, so it goes to the log only.
        log.warn("Database rule violated: {}", ex.getMostSpecificCause().getMessage());
        String message = "The request conflicts with existing data";
        return buildError(HttpStatus.CONFLICT, ErrorCode.DATA_INTEGRITY_VIOLATION, message, request);
    }

    /** 503: the database can't be reached. Not a bug and not the client's fault: "try again later". */
    @ExceptionHandler({CannotCreateTransactionException.class, DataAccessResourceFailureException.class})
    public ResponseEntity<ErrorResponse> handleDatabaseDown(Exception ex, HttpServletRequest request) {
        log.error("Database unavailable: {}", ex.getMessage());
        String message = "The service is temporarily unavailable. Please retry in a few seconds.";
        return buildError(HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.SERVICE_UNAVAILABLE, message, request);
    }

    // =====================================================================
    // 5. Anything else is a bug (500)
    // =====================================================================

    /** 500: the full error goes to the log; the client only gets a safe message. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("Unexpected error", ex);
        String message = "An unexpected error occurred. Quote requestId "
                + MDC.get(RequestIdFilter.MDC_KEY) + " when reporting this problem.";
        return buildError(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_ERROR, message, request);
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    private ResponseEntity<ErrorResponse> buildError(HttpStatus status, ErrorCode code, String message,
                                                     HttpServletRequest request) {
        return buildError(status, code, message, request, List.of());
    }

    /** Builds the error body (the same shape for every error) and writes one log line. */
    private ResponseEntity<ErrorResponse> buildError(HttpStatus status, ErrorCode code, String message,
                                                     HttpServletRequest request, List<FieldErrorDetail> fieldErrors) {
        log.warn("{} {} -> {} {}", request.getMethod(), request.getRequestURI(), status.value(), message);

        ErrorResponse body = new ErrorResponse(
                Instant.now(),
                status.value(),                    // e.g. 404
                status.getReasonPhrase(),          // e.g. "Not Found"
                code,                              // e.g. RESOURCE_NOT_FOUND
                message,
                request.getRequestURI(),           // e.g. /api/v1/tasks/99
                MDC.get(RequestIdFilter.MDC_KEY),  // same id as in the logs and the X-Request-Id header
                fieldErrors);
        return ResponseEntity.status(status).body(body);
    }

    /** For an enum type, returns ". Allowed values: [LOW, MEDIUM, HIGH]"; otherwise nothing. */
    private static String allowedValues(Class<?> type) {
        if (type != null && type.isEnum()) {
            return ". Allowed values: " + Arrays.toString(type.getEnumConstants());
        }
        return "";
    }
}
