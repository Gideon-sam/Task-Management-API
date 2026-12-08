package com.growfin.taskapi.exception;

/** Stable, machine-readable error codes returned in {@link ErrorResponse#errorCode()}. */
public enum ErrorCode {
    VALIDATION_FAILED,        // 400
    MALFORMED_REQUEST,        // 400
    INVALID_PARAMETER,        // 400
    RESOURCE_NOT_FOUND,       // 404
    ENDPOINT_NOT_FOUND,       // 404
    METHOD_NOT_ALLOWED,       // 405
    UNSUPPORTED_MEDIA_TYPE,   // 415
    DUPLICATE_RESOURCE,       // 409
    VERSION_CONFLICT,         // 409
    RESOURCE_IN_USE,          // 409
    DATA_INTEGRITY_VIOLATION, // 409
    SERVICE_UNAVAILABLE,      // 503
    INTERNAL_ERROR            // 500
}
