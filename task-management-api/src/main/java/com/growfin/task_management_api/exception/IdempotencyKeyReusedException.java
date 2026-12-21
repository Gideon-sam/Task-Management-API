package com.growfin.task_management_api.exception;

// The same Idempotency-Key was sent again with a different request body. Answered with 422.
public class IdempotencyKeyReusedException extends RuntimeException {
    public IdempotencyKeyReusedException(String message) {
        super(message);
    }
}
