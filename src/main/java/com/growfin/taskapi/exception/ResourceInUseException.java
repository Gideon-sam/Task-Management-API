package com.growfin.taskapi.exception;

/** A user cannot be deleted while it still has tasks. Mapped to 409. */
public class ResourceInUseException extends RuntimeException {

    public ResourceInUseException(String message) {
        super(message);
    }
}
