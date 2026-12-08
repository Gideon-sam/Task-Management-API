package com.growfin.taskapi.exception;

/**
 * Thrown when deleting a user who still has tasks.
 * GlobalExceptionHandler turns it into 409 Conflict.
 */
public class ResourceInUseException extends RuntimeException {

    public ResourceInUseException(String message) {
        super(message);
    }
}
