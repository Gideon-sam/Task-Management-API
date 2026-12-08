package com.growfin.taskapi.exception;

/** The email is already used by another user. Mapped to 409. */
public class DuplicateResourceException extends RuntimeException {

    public DuplicateResourceException(String message) {
        super(message);
    }
}
