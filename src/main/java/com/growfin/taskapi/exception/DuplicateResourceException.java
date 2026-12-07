package com.growfin.taskapi.exception;

import org.springframework.http.HttpStatus;

/** 409: creating or updating would break a uniqueness rule (e.g. email already used). */
public class DuplicateResourceException extends ApiException {

    public DuplicateResourceException(String message) {
        super(HttpStatus.CONFLICT, ErrorCode.DUPLICATE_RESOURCE, message);
    }
}
