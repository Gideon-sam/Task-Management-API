package com.growfin.taskapi.exception;

/**
 * The "errorCode" field of every error response. A frontend can check these
 * fixed codes instead of reading the English message, which may change.
 */
public enum ErrorCode {
    VALIDATION_FAILED,        // 400: a body field breaks a rule (@NotBlank, @Email, ...)
    MALFORMED_REQUEST,        // 400: the body is not valid JSON, or a value is impossible
    INVALID_PARAMETER,        // 400: a value in the URL is wrong (/tasks/abc, ?sort=password)
    RESOURCE_NOT_FOUND,       // 404: the user or task id doesn't exist
    ENDPOINT_NOT_FOUND,       // 404: the URL doesn't exist
    METHOD_NOT_ALLOWED,       // 405: e.g. PATCH /api/v1/users
    UNSUPPORTED_MEDIA_TYPE,   // 415: the body is not JSON
    DUPLICATE_RESOURCE,       // 409: the email is already used
    VERSION_CONFLICT,         // 409: someone else changed it since you read it
    RESOURCE_IN_USE,          // 409: deleting a user who still has tasks
    DATA_INTEGRITY_VIOLATION, // 409: a database rule blocked the change
    SERVICE_UNAVAILABLE,      // 503: the database is down
    INTERNAL_ERROR            // 500: a bug
}
