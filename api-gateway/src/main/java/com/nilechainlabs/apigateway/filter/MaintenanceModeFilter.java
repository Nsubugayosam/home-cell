package com.nilechainlabs.apigateway.filter;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Platform-wide read-only lockdown. A {@link GlobalFilter} rather than a per-route
 * {@code GatewayFilterFactory} (like {@code AuthenticationFilter}) deliberately — maintenance mode
 * is a cross-cutting concern that must apply to every route without editing {@code GatewayConfig}'s
 * route blocks each time a new service is added.
 *
 * <p>Only mutating verbs are blocked (read-only browsing stays available during maintenance). Auth
 * is always exempt so an admin can still log in and turn maintenance mode back off. Toggled via the
 * {@code MAINTENANCE_MODE} env var and picked up on next request — no polling, no remote dependency.
 */
@Component
public class MaintenanceModeFilter implements GlobalFilter, Ordered {

    private static final List<HttpMethod> MUTATING_METHODS =
            List.of(HttpMethod.POST, HttpMethod.PUT, HttpMethod.PATCH, HttpMethod.DELETE);

    private static final List<String> EXEMPT_PATH_PREFIXES = List.of("/api/v1/auth/", "/actuator/");

    @Value("${MAINTENANCE_MODE:false}")
    private boolean maintenanceMode;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();

        if (!maintenanceMode
                || !MUTATING_METHODS.contains(request.getMethod())
                || isExempt(request.getURI().getPath())) {
            return chain.filter(exchange);
        }

        exchange.getResponse().setStatusCode(HttpStatus.SERVICE_UNAVAILABLE);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        DataBuffer buffer = exchange.getResponse().bufferFactory().wrap(
                "{\"message\":\"The platform is in maintenance mode. Read access remains available; changes are temporarily disabled.\"}"
                        .getBytes(StandardCharsets.UTF_8));
        return exchange.getResponse().writeWith(Mono.just(buffer));
    }

    private boolean isExempt(String path) {
        return EXEMPT_PATH_PREFIXES.stream().anyMatch(path::startsWith);
    }

    /** Runs before AuthenticationFilter-style per-route filters — no point validating a JWT for a request we're about to reject. */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 1;
    }
}
