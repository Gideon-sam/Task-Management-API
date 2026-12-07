package com.growfin.taskapi.exception;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;

/**
 * The JSON body of EVERY error the API returns. Example:
 * <pre>
 * {
 *   "timestamp": "2026-12-08T10:15:30Z",
 *   "status": 400,
 *   "error": "Bad Request",
 *   "errorCode": "VALIDATION_FAILED",
 *   "message": "Request has 2 invalid field(s)",
 *   "path": "/api/v1/users",
 *   "requestId": "8f14e45f-...",
 *   "fieldErrors": [
 *     { "field": "email", "message": "email must be a valid email address" },
 *     { "field": "name",  "message": "name is required" }
 *   ]
 * }
 * </pre>
 * One fixed shape means the frontend needs one piece of error-handling code.
 * requestId is also printed in the server logs, so a user can report it and
 * we can find exactly what happened.
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY) // leave out "fieldErrors" when there are none
public record ErrorResponse(
        Instant timestamp,
        int status,
        String error,
        ErrorCode errorCode,
        String message,
        String path,
        String requestId,
        List<FieldErrorDetail> fieldErrors
) {

    /** One invalid field: which field, and what is wrong with it. */
    public record FieldErrorDetail(String field, String message) {
    }
}
