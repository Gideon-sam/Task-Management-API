package com.growfin.taskapi.exception;

/** One invalid request field and the reason it was rejected. */
public record FieldErrorDetail(String field, String message) {
}
