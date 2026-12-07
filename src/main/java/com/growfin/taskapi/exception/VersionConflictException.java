package com.growfin.taskapi.exception;

import org.springframework.http.HttpStatus;

/**
 * 409: the client tried to update an old copy of a resource.
 * The client should GET the resource again, re-apply its change and retry.
 */
public class VersionConflictException extends ApiException {

    public VersionConflictException(String resourceName, Long id, Long expectedVersion, Long actualVersion) {
        super(HttpStatus.CONFLICT, ErrorCode.VERSION_CONFLICT,
                resourceName + " with id " + id + " was modified by someone else (you sent version "
                        + expectedVersion + ", current version is " + actualVersion
                        + "). Fetch it again and retry.");
    }
}
