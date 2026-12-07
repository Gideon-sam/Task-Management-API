package com.growfin.taskapi.exception;

import org.springframework.http.HttpStatus;

/** 400: a request parameter is syntactically fine but not allowed (e.g. sorting by an unknown field). */
public class InvalidRequestException extends ApiException {

    public InvalidRequestException(String message) {
        super(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_PARAMETER, message);
    }
}
