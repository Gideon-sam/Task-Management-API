package com.growfin.taskapi.exception;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;

/**
 * The JSON body of every error the API returns. Example:
 * <pre>
 * {
 *   "timestamp": "2026-12-08T10:15:30Z",
 *   "status": 404,
 *   "error": "Not Found",
 *   "errorCode": "RESOURCE_NOT_FOUND",
 *   "message": "Task with id 99 was not found",
 *   "path": "/api/v1/tasks/99",
 *   "requestId": "8f14e45f-..."
 * }
 * </pre>
 * fieldErrors is only included for validation errors (it is left out when empty).
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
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
}
