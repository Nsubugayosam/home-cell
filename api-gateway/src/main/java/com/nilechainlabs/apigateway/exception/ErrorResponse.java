package com.nilechainlabs.apigateway.exception;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.Map;

/** Standard error envelope returned to clients: {@code {"error": {...}}} per the API conventions. */
@Getter
@Builder
public class ErrorResponse {
    private final int status;
    private final String error;
    private final String message;
    private final String errorCode;
    private final String correlationId;
    private final Instant timestamp;
    private final String path;
    private final Map<String, Object> details;
}
