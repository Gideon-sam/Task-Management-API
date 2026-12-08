package com.growfin.taskapi.exception;

/** The client sent an outdated version (optimistic locking). Mapped to 409. */
public class VersionConflictException extends RuntimeException {

    public VersionConflictException(String resourceName, Long id, Long sentVersion, Long currentVersion) {
        super(resourceName + " with id " + id + " was changed by someone else (you sent version "
                + sentVersion + ", current version is " + currentVersion + "). Get it again and retry.");
    }
}
