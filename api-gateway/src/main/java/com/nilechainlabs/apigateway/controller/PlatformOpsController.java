package com.nilechainlabs.apigateway.controller;

import com.nilechainlabs.apigateway.client.AuthenticationServiceClient;
import com.nilechainlabs.apigateway.dto.PlatformHealthResponse;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.ReactiveDiscoveryClient;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The first real diagnostics endpoint for the platform's operational state: each service's raw
 * {@code /actuator/health} is only reachable one at a time, and this gateway's own
 * {@code HealthController} always reports a static "UP" regardless of anything downstream. This
 * aggregates across every service registered with Eureka into one view.
 *
 * <p>Deliberately backend-driven rather than a frontend that calls every service directly: the
 * gateway is the one place already registered with Eureka and already holding the resilience4j
 * {@link CircuitBreakerRegistry} for every route, so aggregation belongs here, not duplicated in
 * the browser.
 *
 * <p><b>Authorization note:</b> this controller is served locally by the gateway, not proxied
 * through a {@code GatewayConfig} route — so {@code AuthenticationFilter} (a per-route
 * {@code GatewayFilter}) never runs for it, and api-gateway's own {@code SecurityConfig}
 * deliberately leaves {@code anyExchange().permitAll()} with no {@code oauth2ResourceServer()},
 * since real enforcement lives per-route in that filter (see its own javadoc). A
 * {@code @PreAuthorize} here would have no populated {@code Authentication} to evaluate and
 * would either no-op or throw, not protect anything. Instead this endpoint validates the bearer
 * token itself, exactly the way {@code AuthenticationFilter} does for every proxied route,
 * and checks the returned authorities for {@code SYSTEM_CONFIG:VIEW} before proceeding —
 * self-contained, so it doesn't require changing shared routing/security plumbing.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/admin/platform-health")
public class PlatformOpsController {

    private static final String REQUIRED_AUTHORITY = "SYSTEM_CONFIG:VIEW";

    private final ReactiveDiscoveryClient discoveryClient;
    private final WebClient webClient;
    private final AuthenticationServiceClient authClient;
    private final CircuitBreakerRegistry circuitBreakerRegistry;
    private final String selfServiceId;

    private static final Duration HEALTH_CHECK_TIMEOUT = Duration.ofSeconds(3);
    /** Same budget as the health check above it — breaker state is no more urgent to fetch than
     *  liveness is, and a slow/unreachable instance shouldn't stall the whole aggregate view. */
    private static final Duration BREAKER_CHECK_TIMEOUT = Duration.ofSeconds(3);

    public PlatformOpsController(ReactiveDiscoveryClient discoveryClient,
                                  WebClient.Builder webClientBuilder,
                                  AuthenticationServiceClient authClient,
                                  CircuitBreakerRegistry circuitBreakerRegistry,
                                  @Value("${spring.application.name:api-gateway}") String selfServiceId) {
        this.discoveryClient = discoveryClient;
        this.webClient = webClientBuilder.build();
        this.authClient = authClient;
        this.circuitBreakerRegistry = circuitBreakerRegistry;
        this.selfServiceId = selfServiceId;
    }

    @GetMapping
    public Mono<ResponseEntity<?>> getPlatformHealth(ServerHttpRequest request) {
        String authHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        String token = authHeader != null && authHeader.startsWith("Bearer ") ? authHeader.substring(7) : null;
        if (token == null) {
            return Mono.just(ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", "Authentication required")));
        }

        return authClient.validate(token)
                .flatMap(identity -> {
                    @SuppressWarnings("unchecked")
                    List<String> authorities = (List<String>) identity.getOrDefault("authorities", List.of());
                    if (!authorities.contains(REQUIRED_AUTHORITY)) {
                        return Mono.just(ResponseEntity.status(HttpStatus.FORBIDDEN)
                                .<Object>body(Map.of("message", "Requires " + REQUIRED_AUTHORITY)));
                    }
                    return buildHealthResponse().map(body -> (ResponseEntity<?>) ResponseEntity.ok(body));
                })
                .onErrorResume(WebClientResponseException.class,
                        e -> Mono.just(ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", "Authentication failed"))));
    }

    private Mono<PlatformHealthResponse> buildHealthResponse() {
        Mono<List<PlatformHealthResponse.ServiceHealth>> servicesMono =
                discoveryClient.getServices().flatMap(this::checkServiceHealth).collectList();

        Mono<List<PlatformHealthResponse.CircuitBreakerStatus>> breakersMono =
                discoveryClient.getServices()
                        // The gateway's own breakers are read in-process below — polling itself
                        // over HTTP would just be a slower way to get the same answer.
                        .filter(serviceId -> !serviceId.equalsIgnoreCase(selfServiceId))
                        .flatMap(this::checkServiceCircuitBreakers)
                        .collectList()
                        .map(remote -> {
                            List<PlatformHealthResponse.CircuitBreakerStatus> all =
                                    new ArrayList<>(circuitBreakerStatuses());
                            all.addAll(remote);
                            return all;
                        });

        return Mono.zip(servicesMono, breakersMono)
                .map(tuple -> PlatformHealthResponse.builder()
                        .services(tuple.getT1())
                        .circuitBreakers(tuple.getT2())
                        .build());
    }

    /**
     * Polls one service's own {@code /api/v1/internal/resilience/circuit-breakers} endpoint (where
     * a service chooses to expose one) so the platform-wide view can span every JVM's breakers, not
     * just this gateway's own — each service's {@code CircuitBreakerRegistry} is process-local, so
     * there is no other way to see them from here. Same defensive shape as {@link
     * #checkServiceHealth}: an unreachable or slow instance (or one that doesn't expose the
     * endpoint at all) contributes an empty list rather than failing the whole aggregate.
     */
    private Flux<PlatformHealthResponse.CircuitBreakerStatus> checkServiceCircuitBreakers(String serviceId) {
        return discoveryClient.getInstances(serviceId)
                .next()
                .flatMapMany(instance -> {
                    String url = instance.getUri() + "/api/v1/internal/resilience/circuit-breakers";
                    return webClient.get()
                            .uri(url)
                            .retrieve()
                            .bodyToFlux(Map.class)
                            .timeout(BREAKER_CHECK_TIMEOUT)
                            .map(raw -> PlatformHealthResponse.CircuitBreakerStatus.builder()
                                    .serviceId(serviceId)
                                    .name(String.valueOf(raw.get("name")))
                                    .state(String.valueOf(raw.get("state")))
                                    .failureRate(toFloat(raw.get("failureRatePercent")))
                                    .build())
                            .onErrorResume(e -> {
                                log.debug("Circuit breaker fetch failed for {} at {}: {}", serviceId, url, e.getMessage());
                                return Flux.empty();
                            });
                });
    }

    private float toFloat(Object value) {
        if (value instanceof Number number) {
            return number.floatValue();
        }
        return -1f;
    }

    private Mono<PlatformHealthResponse.ServiceHealth> checkServiceHealth(String serviceId) {
        return discoveryClient.getInstances(serviceId)
                .collectList()
                .flatMap(instances -> {
                    if (instances.isEmpty()) {
                        return Mono.just(serviceHealth(serviceId, "NO_INSTANCES", 0));
                    }
                    ServiceInstance instance = instances.get(0);
                    String healthUrl = instance.getUri() + "/actuator/health";
                    return webClient.get()
                            .uri(healthUrl)
                            .retrieve()
                            .bodyToMono(Map.class)
                            .timeout(HEALTH_CHECK_TIMEOUT)
                            .map(body -> serviceHealth(
                                    serviceId,
                                    String.valueOf(body.getOrDefault("status", "UNKNOWN")),
                                    instances.size()))
                            .onErrorResume(e -> {
                                log.debug("Health check failed for {} at {}: {}", serviceId, healthUrl, e.getMessage());
                                return Mono.just(serviceHealth(serviceId, "DOWN", instances.size()));
                            });
                });
    }

    private PlatformHealthResponse.ServiceHealth serviceHealth(String serviceId, String status, int instanceCount) {
        return PlatformHealthResponse.ServiceHealth.builder()
                .serviceId(serviceId)
                .status(status)
                .instanceCount(instanceCount)
                .build();
    }

    private List<PlatformHealthResponse.CircuitBreakerStatus> circuitBreakerStatuses() {
        return circuitBreakerRegistry.getAllCircuitBreakers().stream()
                .map(cb -> PlatformHealthResponse.CircuitBreakerStatus.builder()
                        .serviceId(selfServiceId)
                        .name(cb.getName())
                        .state(cb.getState().name())
                        .failureRate(cb.getMetrics().getFailureRate())
                        .build())
                .toList();
    }
}
