package com.growfin.taskapi.exception;

import org.springframework.http.HttpStatus;

/** 404: the requested user or task does not exist. */
public class ResourceNotFoundException extends ApiException {

    public ResourceNotFoundException(String resourceName, Long id) {
        super(HttpStatus.NOT_FOUND, ErrorCode.RESOURCE_NOT_FOUND,
                resourceName + " with id " + id + " was not found");
    }
}
