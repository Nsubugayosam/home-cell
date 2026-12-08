package com.nilechainlabs.cell.exception;

import org.springframework.http.HttpStatus;

/** The request conflicts with the resource's current state. */
public class ConflictException extends BusinessException {
    public ConflictException(String message) {
        super(message, HttpStatus.CONFLICT, "CONFLICT");
    }
}
