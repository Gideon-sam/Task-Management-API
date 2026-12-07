package com.growfin.taskapi.exception;

import org.springframework.http.HttpStatus;

/**
 * Parent class of the exceptions our own code throws on purpose
 * (ResourceNotFoundException, DuplicateResourceException, ...).
 * <p>
 * Each child class says which HTTP status and error code it means, so
 * GlobalExceptionHandler needs only ONE method to handle all of them.
 * <p>
 * It extends RuntimeException, so methods don't need "throws" clauses,
 * and Spring rolls back the database transaction automatically.
 */
public abstract class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final ErrorCode errorCode;

    protected ApiException(HttpStatus status, ErrorCode errorCode, String message) {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }
}
