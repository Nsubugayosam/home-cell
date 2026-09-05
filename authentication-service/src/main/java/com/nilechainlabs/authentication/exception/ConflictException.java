package com.nilechainlabs.authentication.exception;

import org.springframework.http.HttpStatus;

/** The request conflicts with the resource's current state (e.g. a duplicate unique field). */
public class ConflictException extends BusinessException {
    public ConflictException(String message) {
        super(message, HttpStatus.CONFLICT, "CONFLICT");
    }
}
