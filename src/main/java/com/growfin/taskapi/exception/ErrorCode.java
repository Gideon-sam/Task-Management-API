package com.growfin.taskapi.exception;

/**
 * Stable, machine-readable error codes returned in every error response
 * ("errorCode" field). A frontend can switch on these codes instead of
 * parsing English messages, which may change.
 */
public enum ErrorCode {
    VALIDATION_FAILED,
    MALFORMED_REQUEST,
    INVALID_PARAMETER,
    MISSING_PARAMETER,
    RESOURCE_NOT_FOUND,
    ENDPOINT_NOT_FOUND,
    METHOD_NOT_ALLOWED,
    UNSUPPORTED_MEDIA_TYPE,
    DUPLICATE_RESOURCE,
    VERSION_CONFLICT,
    RESOURCE_IN_USE,
    DATA_INTEGRITY_VIOLATION,
    SERVICE_UNAVAILABLE,
    INTERNAL_ERROR
}
