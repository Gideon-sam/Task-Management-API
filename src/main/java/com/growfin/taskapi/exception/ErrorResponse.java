package com.growfin.taskapi.exception;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;

/** The body of every error response. {@code fieldErrors} is omitted when empty. */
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
