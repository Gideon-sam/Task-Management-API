package com.growfin.taskapi.exception;

/**
 * Thrown when an email is already used by another user.
 * GlobalExceptionHandler turns it into 409 Conflict.
 */
public class DuplicateResourceException extends RuntimeException {

    public DuplicateResourceException(String message) {
        super(message);
    }
}
