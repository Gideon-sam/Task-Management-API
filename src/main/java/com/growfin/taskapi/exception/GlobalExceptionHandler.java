package com.growfin.taskapi.exception;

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
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import tools.jackson.databind.exc.InvalidFormatException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Catches exceptions thrown anywhere in a request and turns them into a clean
 * JSON {@link ErrorResponse} with the right HTTP status.
 * <p>
 * How it works: when a controller (or the service it calls) throws, Spring
 * looks here for an {@code @ExceptionHandler} method whose parameter type
 * matches the exception, calls it, and sends its return value to the client.
 * So controllers and services never need try/catch just to build an error
 * response; they simply throw.
 * <p>
 * Reading guide - every error the API can return:
 * <pre>
 *  400 VALIDATION_FAILED       body fields break a rule (@NotBlank, @Email, ...)
 *  400 MALFORMED_REQUEST       body is not valid JSON, or a value has the wrong type
 *  400 INVALID_PARAMETER       query/path parameter has the wrong type or value
 *  400 MISSING_PARAMETER       a required query parameter is missing
 *  404 RESOURCE_NOT_FOUND      user/task id does not exist
 *  404 ENDPOINT_NOT_FOUND      the URL itself does not exist
 *  405 METHOD_NOT_ALLOWED      e.g. PATCH on /api/v1/users
 *  415 UNSUPPORTED_MEDIA_TYPE  body is not sent as application/json
 *  409 DUPLICATE_RESOURCE      email already used
 *  409 VERSION_CONFLICT        someone else updated the resource first
 *  409 RESOURCE_IN_USE         deleting a user who still owns tasks
 *  409 DATA_INTEGRITY_VIOLATION database constraint blocked the change
 *  503 SERVICE_UNAVAILABLE     the database is down; retry later
 *  500 INTERNAL_ERROR          a bug; details are logged, never sent to the client
 * </pre>
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // ------------------------------------------------------------------
    // 1. Our own exceptions (404 not found, 409 conflicts, 400 bad sort)
    // ------------------------------------------------------------------

    /** Handles every subclass of ApiException: the exception already knows its status and code. */
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> handleApiException(ApiException ex, HttpServletRequest request) {
        log.warn("{} {} -> {} {}", request.getMethod(), request.getRequestURI(), ex.getStatus().value(), ex.getMessage());
        return buildResponse(ex.getStatus(), ex.getErrorCode(), ex.getMessage(), request);
    }

    // ------------------------------------------------------------------
    // 2. Validation errors (400)
    // ------------------------------------------------------------------

    /** A @Valid request body broke one or more rules. We list every bad field, not just the first. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleBodyValidation(MethodArgumentNotValidException ex,
                                                              HttpServletRequest request) {
        List<ErrorResponse.FieldErrorDetail> fieldErrors = new ArrayList<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.add(new ErrorResponse.FieldErrorDetail(error.getField(), error.getDefaultMessage()));
        }

        String message = "Request has " + fieldErrors.size() + " invalid field(s)";
        log.warn("{} {} -> 400 {}: {}", request.getMethod(), request.getRequestURI(), message, fieldErrors);
        return buildResponse(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, message, request, fieldErrors);
    }

    /**
     * A rule on a path, query or header parameter failed, e.g. @Positive on {id} with id = -5.
     * <p>
     * Note: when a method has such a rule (like PUT /users/{id} with @Positive id), Spring
     * checks the @Valid body in the same step and reports body errors here too. A body
     * error is a FieldError, so we use its field name ("email") instead of the
     * parameter name ("request").
     */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ErrorResponse> handleParameterValidation(HandlerMethodValidationException ex,
                                                                   HttpServletRequest request) {
        List<ErrorResponse.FieldErrorDetail> fieldErrors = new ArrayList<>();
        ex.getParameterValidationResults().forEach(result -> {
            String parameterName = result.getMethodParameter().getParameterName();
            result.getResolvableErrors().forEach(error -> {
                String name = (error instanceof FieldError fieldError) ? fieldError.getField() : parameterName;
                fieldErrors.add(new ErrorResponse.FieldErrorDetail(name, error.getDefaultMessage()));
            });
        });

        String message = "Request has " + fieldErrors.size() + " invalid field(s)";
        log.warn("{} {} -> 400 {}: {}", request.getMethod(), request.getRequestURI(), message, fieldErrors);
        return buildResponse(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, message, request, fieldErrors);
    }

    /**
     * The body could not be read: invalid JSON, a missing body, or a value of the
     * wrong type such as "status": "FINISHED" or "dueDate": "tomorrow".
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadableBody(HttpMessageNotReadableException ex,
                                                              HttpServletRequest request) {
        String message = "Request body is missing or is not valid JSON";

        // If Jackson tells us exactly which field had a bad value, say so.
        if (ex.getCause() instanceof InvalidFormatException formatError && !formatError.getPath().isEmpty()) {
            String field = formatError.getPath().get(formatError.getPath().size() - 1).getPropertyName();
            message = "Invalid value '" + formatError.getValue() + "' for field '" + field + "'"
                    + describeExpectedType(formatError.getTargetType());
        }

        log.warn("{} {} -> 400 {}", request.getMethod(), request.getRequestURI(), message);
        return buildResponse(HttpStatus.BAD_REQUEST, ErrorCode.MALFORMED_REQUEST, message, request);
    }

    /** A path or query parameter has the wrong type, e.g. /tasks/abc or ?status=FINISHED. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleParameterTypeMismatch(MethodArgumentTypeMismatchException ex,
                                                                     HttpServletRequest request) {
        String message = "Invalid value '" + ex.getValue() + "' for parameter '" + ex.getName() + "'"
                + describeExpectedType(ex.getRequiredType());

        log.warn("{} {} -> 400 {}", request.getMethod(), request.getRequestURI(), message);
        return buildResponse(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_PARAMETER, message, request);
    }

    /** A required query parameter was not sent. */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorResponse> handleMissingParameter(MissingServletRequestParameterException ex,
                                                                HttpServletRequest request) {
        String message = "Required parameter '" + ex.getParameterName() + "' is missing";
        return buildResponse(HttpStatus.BAD_REQUEST, ErrorCode.MISSING_PARAMETER, message, request);
    }

    // ------------------------------------------------------------------
    // 3. Wrong URL, wrong method, wrong content type (404, 405, 415)
    // ------------------------------------------------------------------

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleUnknownEndpoint(NoResourceFoundException ex,
                                                               HttpServletRequest request) {
        String message = "No endpoint " + request.getMethod() + " " + request.getRequestURI();
        return buildResponse(HttpStatus.NOT_FOUND, ErrorCode.ENDPOINT_NOT_FOUND, message, request);
    }

    /** Also sets the "Allow" header, which the HTTP standard requires for 405 responses. */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotAllowed(HttpRequestMethodNotSupportedException ex,
                                                                HttpServletRequest request) {
        String message = "Method " + ex.getMethod() + " is not allowed on " + request.getRequestURI()
                + ". Allowed: " + ex.getSupportedHttpMethods();

        HttpHeaders headers = new HttpHeaders();
        if (ex.getSupportedHttpMethods() != null) {
            headers.setAllow(ex.getSupportedHttpMethods());
        }
        ErrorResponse body = createBody(HttpStatus.METHOD_NOT_ALLOWED, ErrorCode.METHOD_NOT_ALLOWED, message, request, List.of());
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).headers(headers).body(body);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleUnsupportedMediaType(HttpMediaTypeNotSupportedException ex,
                                                                    HttpServletRequest request) {
        String message = "Content-Type '" + ex.getContentType() + "' is not supported. Use 'application/json'";
        return buildResponse(HttpStatus.UNSUPPORTED_MEDIA_TYPE, ErrorCode.UNSUPPORTED_MEDIA_TYPE, message, request);
    }

    // ------------------------------------------------------------------
    // 4. Database-level conflicts (409) - safety nets behind the service checks
    // ------------------------------------------------------------------

    /**
     * Two requests updated the same row at the same moment. Both read version 3;
     * the first saved version 4; the second's "UPDATE ... WHERE version = 3"
     * matched nothing, so Hibernate threw this.
     */
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<ErrorResponse> handleOptimisticLock(ObjectOptimisticLockingFailureException ex,
                                                              HttpServletRequest request) {
        log.warn("{} {} -> 409 concurrent modification", request.getMethod(), request.getRequestURI());
        String message = "The resource was modified by another request at the same time. Fetch it again and retry.";
        return buildResponse(HttpStatus.CONFLICT, ErrorCode.VERSION_CONFLICT, message, request);
    }

    /** A database constraint (unique, foreign key, check) blocked a change that the services didn't catch. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrity(DataIntegrityViolationException ex,
                                                             HttpServletRequest request) {
        // The real database message can reveal table names, so it goes to the log only.
        log.warn("{} {} -> 409 data integrity violation: {}", request.getMethod(), request.getRequestURI(),
                ex.getMostSpecificCause().getMessage());
        String message = "The request conflicts with existing data";
        return buildResponse(HttpStatus.CONFLICT, ErrorCode.DATA_INTEGRITY_VIOLATION, message, request);
    }

    // ------------------------------------------------------------------
    // 5. The database is down or unreachable (503)
    // ------------------------------------------------------------------

    /**
     * Not a bug in our code and not the client's fault: a dependency is down.
     * 503 tells clients and load balancers "try again later".
     * CannotCreateTransactionException = could not get a DB connection to start a transaction.
     * DataAccessResourceFailureException = the connection broke while talking to the DB.
     */
    @ExceptionHandler({CannotCreateTransactionException.class, DataAccessResourceFailureException.class})
    public ResponseEntity<ErrorResponse> handleDatabaseDown(Exception ex, HttpServletRequest request) {
        log.error("{} {} -> 503 database unavailable: {}", request.getMethod(), request.getRequestURI(), ex.getMessage());
        String message = "The service is temporarily unavailable. Please retry in a few seconds.";
        return buildResponse(HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.SERVICE_UNAVAILABLE, message, request);
    }

    // ------------------------------------------------------------------
    // 6. Anything else is a bug (500)
    // ------------------------------------------------------------------

    /**
     * Last line of defence. The full stack trace goes to the log (with the
     * requestId), but the client only sees a generic message, so internal
     * details like SQL or class names never leak.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("{} {} -> 500 unexpected error", request.getMethod(), request.getRequestURI(), ex);
        String message = "An unexpected error occurred. Quote requestId " + MDC.get(RequestIdFilter.MDC_KEY)
                + " when reporting this problem.";
        return buildResponse(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_ERROR, message, request);
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private ResponseEntity<ErrorResponse> buildResponse(HttpStatus status, ErrorCode code, String message,
                                                        HttpServletRequest request) {
        return buildResponse(status, code, message, request, List.of());
    }

    private ResponseEntity<ErrorResponse> buildResponse(HttpStatus status, ErrorCode code, String message,
                                                        HttpServletRequest request,
                                                        List<ErrorResponse.FieldErrorDetail> fieldErrors) {
        return ResponseEntity.status(status).body(createBody(status, code, message, request, fieldErrors));
    }

    private ErrorResponse createBody(HttpStatus status, ErrorCode code, String message,
                                     HttpServletRequest request, List<ErrorResponse.FieldErrorDetail> fieldErrors) {
        return new ErrorResponse(
                Instant.now(),
                status.value(),
                status.getReasonPhrase(),
                code,
                message,
                request.getRequestURI(),
                MDC.get(RequestIdFilter.MDC_KEY),
                fieldErrors
        );
    }

    /** Turns a Java type into a hint for the client, e.g. ". Allowed values: [TODO, IN_PROGRESS, DONE]". */
    private static String describeExpectedType(Class<?> type) {
        if (type == null) {
            return "";
        }
        if (type.isEnum()) {
            return ". Allowed values: " + Arrays.toString(type.getEnumConstants());
        }
        if (type == Long.class || type == long.class || type == Integer.class || type == int.class) {
            return ". Expected a whole number";
        }
        if (type.getSimpleName().equals("LocalDate")) {
            return ". Expected a date in the format yyyy-MM-dd";
        }
        return ". Expected type " + type.getSimpleName();
    }
}
