package com.nilechainlabs.apigateway.exception;

import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;

import java.time.Instant;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ErrorResponse> handleResponseStatusException(
            ResponseStatusException ex, ServerWebExchange exchange) {
        HttpStatus status = (HttpStatus) ex.getStatusCode();
        log.warn("Gateway error ({}): {}", status.value(), ex.getReason());
        return buildErrorResponse(status, "Request could not be processed.",
                ex.getReason() != null ? ex.getReason() : "Gateway routing error", null, exchange);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGeneralException(
            Exception ex, ServerWebExchange exchange) {
        log.error("Critical gateway error: ", ex);
        return buildErrorResponse(HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected error occurred.", "Internal server error", null, exchange);
    }

    private ResponseEntity<ErrorResponse> buildErrorResponse(
            HttpStatus status, String message, String detail,
            String errorCode, ServerWebExchange exchange) {

        ErrorResponse response = ErrorResponse.builder()
                .status(status.value())
                .error(status.getReasonPhrase())
                .message(detail != null ? detail : message)
                .errorCode(errorCode)
                .correlationId(MDC.get("correlationId"))
                .timestamp(Instant.now())
                .path(exchange != null ? exchange.getRequest().getURI().toString() : null)
                .build();

        return new ResponseEntity<>(response, status);
    }
}
