package com.nilechainlabs.apigateway.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.HashMap;
import java.util.Map;

/**
 * Fallback mechanism for Resilience4j.
 * Triggered when a downstream service is unresponsive or "Circuit is Open".
 */
@RestController
@RequestMapping("/fallback")
public class FallbackController {

    @RequestMapping("/auth")
    public ResponseEntity<Map<String, Object>> authFallback() {
        return createResponse("Identity Management is currently unavailable. Please try again in a moment.");
    }

    @RequestMapping("/generic")
    public ResponseEntity<Map<String, Object>> genericFallback() {
        return createResponse("Service is taking longer than usual to respond. Please check back shortly.");
    }

    private ResponseEntity<Map<String, Object>> createResponse(String message) {
        Map<String, Object> response = new HashMap<>();
        response.put("timestamp", System.currentTimeMillis());
        response.put("status", HttpStatus.SERVICE_UNAVAILABLE.value());
        response.put("error", "Service Unavailable");
        response.put("message", message);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(response);
    }
}
