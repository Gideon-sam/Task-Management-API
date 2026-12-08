package com.growfin.taskapi.exception;

/**
 * Thrown when a user or task id does not exist.
 * GlobalExceptionHandler turns it into 404 Not Found.
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String resourceName, Long id) {
        super(resourceName + " with id " + id + " was not found");
    }
}
