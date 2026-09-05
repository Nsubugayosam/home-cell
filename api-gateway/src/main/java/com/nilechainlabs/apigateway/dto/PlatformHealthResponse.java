package com.nilechainlabs.apigateway.dto;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

@Getter
@Builder
public class PlatformHealthResponse {
    private final List<ServiceHealth> services;
    private final List<CircuitBreakerStatus> circuitBreakers;

    @Getter
    @Builder
    public static class ServiceHealth {
        private final String serviceId;
        /** UP / DOWN / UNKNOWN / NO_INSTANCES — DOWN and NO_INSTANCES both mean "not answering". */
        private final String status;
        private final int instanceCount;
    }

    @Getter
    @Builder
    public static class CircuitBreakerStatus {
        /** Which service instance this breaker lives in — every service's own CircuitBreakerRegistry
         *  is JVM-local, so without this field two same-named breakers in different services would
         *  be indistinguishable once merged into one platform-wide list. "api-gateway" for breakers
         *  on gateway routes themselves; the Eureka serviceId for everything polled from another
         *  instance's own resilience-status endpoint. */
        private final String serviceId;
        private final String name;
        /** CLOSED / OPEN / HALF_OPEN / DISABLED / FORCED_OPEN (resilience4j CircuitBreaker.State). */
        private final String state;
        private final float failureRate;
    }
}
