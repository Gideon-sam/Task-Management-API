package com.growfin.taskapi.exception;

/**
 * Thrown when the client sends an old version of a user or task
 * (someone else changed it after the client read it).
 * GlobalExceptionHandler turns it into 409 Conflict.
 */
public class VersionConflictException extends RuntimeException {

    public VersionConflictException(String resourceName, Long id, Long sentVersion, Long currentVersion) {
        super(resourceName + " with id " + id + " was changed by someone else (you sent version "
                + sentVersion + ", current version is " + currentVersion + "). Get it again and retry.");
    }
}
