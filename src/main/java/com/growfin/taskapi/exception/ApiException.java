package com.growfin.taskapi.exception;

import org.springframework.http.HttpStatus;

/**
 * Parent of all exceptions our own code throws on purpose.
 * <p>
 * Each subclass decides its HTTP status and error code, so the
 * GlobalExceptionHandler needs only ONE method for all of them, and adding
 * a new error type never requires touching the handler.
 * <p>
 * It extends RuntimeException (unchecked), so services don't need
 * "throws" clauses, and Spring rolls back the transaction automatically.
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
