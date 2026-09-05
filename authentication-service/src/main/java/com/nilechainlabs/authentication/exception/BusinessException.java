package com.nilechainlabs.authentication.exception;

import org.springframework.http.HttpStatus;

/** Base of this service's local exception hierarchy — a domain-rule violation that should surface
 *  to the client as a 4xx with a stable {@code errorCode}, not a raw stack trace. */
public class BusinessException extends RuntimeException {

    private final HttpStatus httpStatus;
    private final String errorCode;

    public BusinessException(String message) {
        this(message, HttpStatus.BAD_REQUEST, "BUSINESS_RULE_VIOLATION");
    }

    public BusinessException(String message, HttpStatus httpStatus, String errorCode) {
        super(message);
        this.httpStatus = httpStatus;
        this.errorCode = errorCode;
    }

    public HttpStatus getHttpStatus() {
        return httpStatus;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
