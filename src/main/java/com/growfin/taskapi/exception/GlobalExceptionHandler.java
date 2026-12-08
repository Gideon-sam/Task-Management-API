package com.growfin.taskapi.exception;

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
 * Catches every exception and turns it into the same JSON error body (ErrorResponse).
 * <p>
 * How it works: when any code throws an exception, Spring calls the method below
 * whose @ExceptionHandler matches that exception, and returns its response.
 * Each method only decides two things: the HTTP status and the message.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // ----- Our own exceptions (thrown by the services) -----

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(ResourceNotFoundException ex, HttpServletRequest request) {
        return buildError(HttpStatus.NOT_FOUND, ErrorCode.RESOURCE_NOT_FOUND, ex.getMessage(), request);
    }

    @ExceptionHandler(DuplicateResourceException.class)
    public ResponseEntity<ErrorResponse> handleDuplicate(DuplicateResourceException ex, HttpServletRequest request) {
        return buildError(HttpStatus.CONFLICT, ErrorCode.DUPLICATE_RESOURCE, ex.getMessage(), request);
    }

    @ExceptionHandler(VersionConflictException.class)
    public ResponseEntity<ErrorResponse> handleVersionConflict(VersionConflictException ex, HttpServletRequest request) {
        return buildError(HttpStatus.CONFLICT, ErrorCode.VERSION_CONFLICT, ex.getMessage(), request);
    }

    @ExceptionHandler(ResourceInUseException.class)
    public ResponseEntity<ErrorResponse> handleInUse(ResourceInUseException ex, HttpServletRequest request) {
        return buildError(HttpStatus.CONFLICT, ErrorCode.RESOURCE_IN_USE, ex.getMessage(), request);
    }

    @ExceptionHandler(InvalidRequestException.class)
    public ResponseEntity<ErrorResponse> handleInvalidRequest(InvalidRequestException ex, HttpServletRequest request) {
        return buildError(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_PARAMETER, ex.getMessage(), request);
    }

    // ----- 400: bad input from the client -----

    /** @Valid found invalid fields in the body. Every invalid field is listed. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleInvalidBody(MethodArgumentNotValidException ex, HttpServletRequest request) {
        List<FieldErrorDetail> fieldErrors = new ArrayList<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.add(new FieldErrorDetail(error.getField(), error.getDefaultMessage()));
        }
        String message = "Request has " + fieldErrors.size() + " invalid field(s)";
        return buildError(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, message, request, fieldErrors);
    }

    /** The body is not valid JSON, or has an unknown value like "status": "FINISHED". */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleBadJson(HttpMessageNotReadableException ex, HttpServletRequest request) {
        String message = "Request body is missing or is not valid JSON";

        // The JSON is fine, but one value is unknown -> say which values are allowed.
        if (ex.getCause() instanceof InvalidFormatException) {
            InvalidFormatException badValue = (InvalidFormatException) ex.getCause();
            message = "Invalid value '" + badValue.getValue() + "'" + allowedValues(badValue.getTargetType());
        }
        return buildError(HttpStatus.BAD_REQUEST, ErrorCode.MALFORMED_REQUEST, message, request);
    }

    /** A value in the URL has the wrong type, e.g. /api/v1/tasks/abc or ?status=FINISHED. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleBadUrlValue(MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        String message = "Invalid value '" + ex.getValue() + "' for parameter '" + ex.getName() + "'"
                + allowedValues(ex.getRequiredType());
        return buildError(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_PARAMETER, message, request);
    }

    // ----- 404 / 405 / 415: wrong URL, wrong method, body is not JSON -----

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleUnknownUrl(NoResourceFoundException ex, HttpServletRequest request) {
        String message = "No endpoint " + request.getMethod() + " " + request.getRequestURI();
        return buildError(HttpStatus.NOT_FOUND, ErrorCode.ENDPOINT_NOT_FOUND, message, request);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleWrongMethod(HttpRequestMethodNotSupportedException ex, HttpServletRequest request) {
        String message = "Method " + ex.getMethod() + " is not allowed here. Allowed: " + Arrays.toString(ex.getSupportedMethods());
        return buildError(HttpStatus.METHOD_NOT_ALLOWED, ErrorCode.METHOD_NOT_ALLOWED, message, request);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleNotJson(HttpMediaTypeNotSupportedException ex, HttpServletRequest request) {
        String message = "Content-Type '" + ex.getContentType() + "' is not supported. Use 'application/json'";
        return buildError(HttpStatus.UNSUPPORTED_MEDIA_TYPE, ErrorCode.UNSUPPORTED_MEDIA_TYPE, message, request);
    }

    // ----- Database problems: 409 and 503 -----

    /** Two requests changed the same row at the same moment (@Version stopped the second one). */
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<ErrorResponse> handleSameMomentUpdate(ObjectOptimisticLockingFailureException ex, HttpServletRequest request) {
        String message = "Someone else changed this at the same moment. Get it again and retry.";
        return buildError(HttpStatus.CONFLICT, ErrorCode.VERSION_CONFLICT, message, request);
    }

    /** A database rule (unique email, foreign key) blocked the change. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDatabaseRule(DataIntegrityViolationException ex, HttpServletRequest request) {
        String message = "The request conflicts with existing data";
        return buildError(HttpStatus.CONFLICT, ErrorCode.DATA_INTEGRITY_VIOLATION, message, request);
    }

    /** The database can't be reached: "try again later". */
    @ExceptionHandler({CannotCreateTransactionException.class, DataAccessResourceFailureException.class})
    public ResponseEntity<ErrorResponse> handleDatabaseDown(Exception ex, HttpServletRequest request) {
        String message = "The service is temporarily unavailable. Please retry in a few seconds.";
        return buildError(HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.SERVICE_UNAVAILABLE, message, request);
    }

    // ----- 500: anything else is a bug -----

    /** The full error goes to the log; the client only gets a safe message (no internal details). */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("Unexpected error", ex);
        String message = "An unexpected error occurred. Quote the requestId when reporting this problem.";
        return buildError(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_ERROR, message, request);
    }

    // ----- Helpers -----

    /** Builds the error response (without field errors). */
    private ResponseEntity<ErrorResponse> buildError(HttpStatus status, ErrorCode code, String message,
                                                     HttpServletRequest request) {
        return buildError(status, code, message, request, List.of());
    }

    /** Builds the error response and writes one log line about it. */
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
                MDC.get(RequestIdFilter.MDC_KEY),  // the request id (also in the logs and the X-Request-Id header)
                fieldErrors);
        return ResponseEntity.status(status).body(body);
    }

    /** For an enum (like TaskStatus) returns ". Allowed values: [...]", otherwise an empty text. */
    private String allowedValues(Class<?> type) {
        if (type != null && type.isEnum()) {
            return ". Allowed values: " + Arrays.toString(type.getEnumConstants());
        }
        return "";
    }
}
