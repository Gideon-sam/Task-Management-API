package com.growfin.taskapi.exception;

/**
 * One invalid field in a request, e.g. { "field": "email", "message": "email must be a valid email address" }.
 */
public record FieldErrorDetail(String field, String message) {
}
