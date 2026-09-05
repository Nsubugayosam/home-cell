package com.nilechainlabs.apigateway.filter;

import java.util.List;

import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;

import com.nilechainlabs.apigateway.client.AuthenticationServiceClient;

import reactor.core.publisher.Mono;

/**
 * {@code /actuator/loggers} is dispatched by Spring Boot Actuator's own
 * {@code WebFluxEndpointHandlerMapping}, which runs ahead of Spring Cloud Gateway's
 * {@code RoutePredicateHandlerMapping} — so neither a {@link org.springframework.cloud.gateway.filter.GlobalFilter}
 * (e.g. {@link InternalPathDenyFilter}) nor the per-route {@link AuthenticationFilter} ever sees a
 * request for it, and api-gateway's own {@code SecurityConfig} deliberately leaves
 * {@code anyExchange().permitAll()} (real request auth lives per-route in
 * {@code AuthenticationFilter} instead — see that class's javadoc).
 *
 * <p>A plain {@link WebFilter} closes the gap: WebFilters run in the outer WebFlux filter chain,
 * ahead of handler-mapping/dispatch, so — unlike a {@code GlobalFilter} — they reliably intercept
 * actuator requests too. Uses the same self-contained bearer-token-validation approach already
 * established by {@link com.nilechainlabs.apigateway.controller.PlatformOpsController} for other
 * locally-served, non-proxied endpoints on this service, rather than introducing a local JWT
 * decoder — this platform's tokens are validated against authentication-service so that
 * revocation (session revoke, refresh-token reuse detection, etc.) is honored, not just the
 * signature.
 */
@Component
public class ActuatorLoggersAuthorizationFilter implements WebFilter, Ordered {

    private static final String REQUIRED_AUTHORITY = "SYSTEM_CONFIG:VIEW";
    private static final String PROTECTED_PATH = "/actuator/loggers";

    private final AuthenticationServiceClient authClient;

    public ActuatorLoggersAuthorizationFilter(AuthenticationServiceClient authClient) {
        this.authClient = authClient;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();
        if (!isProtected(path)) {
            return chain.filter(exchange);
        }

        String authHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        String token = authHeader != null && authHeader.startsWith("Bearer ") ? authHeader.substring(7) : null;
        if (token == null) {
            return reject(exchange, HttpStatus.UNAUTHORIZED);
        }

        return authClient.validate(token)
                .flatMap(identity -> {
                    @SuppressWarnings("unchecked")
                    List<String> authorities = (List<String>) identity.getOrDefault("authorities", List.of());
                    if (!authorities.contains(REQUIRED_AUTHORITY)) {
                        return reject(exchange, HttpStatus.FORBIDDEN);
                    }
                    return chain.filter(exchange);
                })
                .onErrorResume(WebClientResponseException.class, e -> reject(exchange, HttpStatus.UNAUTHORIZED));
    }

    private boolean isProtected(String path) {
        return PROTECTED_PATH.equals(path) || path.startsWith(PROTECTED_PATH + "/");
    }

    private Mono<Void> reject(ServerWebExchange exchange, HttpStatus status) {
        exchange.getResponse().setStatusCode(status);
        return exchange.getResponse().setComplete();
    }

    /** Ahead of Spring Security's own reactive filter (a no-op here, since SecurityConfig
     *  deliberately permits everything) and well ahead of actuator's internal dispatch. */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
