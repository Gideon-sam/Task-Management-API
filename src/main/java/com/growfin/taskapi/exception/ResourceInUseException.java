package com.growfin.taskapi.exception;

import org.springframework.http.HttpStatus;

/** 409: the resource cannot be deleted because other data depends on it (a user who still owns tasks). */
public class ResourceInUseException extends ApiException {

    public ResourceInUseException(String message) {
        super(HttpStatus.CONFLICT, ErrorCode.RESOURCE_IN_USE, message);
    }
}
