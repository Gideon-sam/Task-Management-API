package com.growfin.taskapi.exception;

/**
 * Thrown when a request asks for something we don't allow,
 * for example sorting by a field that is not in the allowed list.
 * GlobalExceptionHandler turns it into 400 Bad Request.
 */
public class InvalidRequestException extends RuntimeException {

    public InvalidRequestException(String message) {
        super(message);
    }
}
