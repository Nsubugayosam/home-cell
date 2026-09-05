package com.nilechainlabs.apigateway.client;

import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.Map;

/**
 * The gateway's one sanctioned internal call to another platform service: delegating token
 * validation to authentication-service's {@code /api/v1/auth/validate}. Every filter/controller
 * that needs to resolve a bearer token's identity (or check it's still valid) goes through this
 * single client instead of each independently resolving a base URL and building the call —
 * previously duplicated four times across {@code AuthenticationFilter},
 * {@code PlatformOpsController}, {@code SseTicketController}, and
 * {@code ActuatorLoggersAuthorizationFilter}, each reading an {@code AUTHENTICATION_SERVICE_URL}
 * env var with a hardcoded fallback and calling it with a plain (non-load-balanced) client.
 *
 * <p>This is not a template for business services to copy: Home Cell's architecture requires
 * service-to-service communication to go through Kafka, not direct REST — the gateway's proxy
 * routes and this one identity-validation delegation are the only exceptions, and both exist
 * because the gateway itself isn't a "business service" in that sense, it's the platform's edge.
 *
 * <p>Uses a {@code @LoadBalanced} client so this resolves through Eureka the same way
 * {@code GatewayConfig}'s {@code lb://AUTHENTICATION-SERVICE} routes do, rather than a fixed host
 * that wouldn't scale across multiple authentication-service instances.
 */
@Component
public class AuthenticationServiceClient {

    private static final String VALIDATE_PATH = "/api/v1/auth/validate";

    private final WebClient webClient;

    public AuthenticationServiceClient(@LoadBalanced WebClient.Builder loadBalancedWebClientBuilder) {
        this.webClient = loadBalancedWebClientBuilder.baseUrl("http://AUTHENTICATION-SERVICE").build();
    }

    /**
     * Validates a bearer token against authentication-service. Resolves to the identity map
     * ({@code userId}, {@code authorities}, ...) on success; the returned {@link Mono} errors with
     * {@link org.springframework.web.reactive.function.client.WebClientResponseException} on a
     * non-2xx response (invalid/expired token, or a structured {@code ACCOUNT_*} rejection) —
     * callers keep their existing {@code onErrorResume} handling for that, unchanged.
     */
    public Mono<Map> validate(String token) {
        return webClient.post()
                .uri(VALIDATE_PATH)
                .bodyValue(Map.of("token", token))
                .retrieve()
                .bodyToMono(Map.class);
    }
}
