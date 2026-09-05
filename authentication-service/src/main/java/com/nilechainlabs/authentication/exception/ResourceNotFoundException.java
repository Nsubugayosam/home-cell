package com.nilechainlabs.authentication.exception;

import org.springframework.http.HttpStatus;

/** The requested resource does not exist. */
public class ResourceNotFoundException extends BusinessException {
    public ResourceNotFoundException(String message) {
        super(message, HttpStatus.NOT_FOUND, "NOT_FOUND");
    }
}
