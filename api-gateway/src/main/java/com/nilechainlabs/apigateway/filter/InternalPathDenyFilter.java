package com.nilechainlabs.apigateway.filter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;

/**
 * Services expose {@code /internal/} endpoints on the assumption that only sibling services can
 * reach them — an assumption the gateway must enforce itself. Any external request whose
 * normalized path contains an {@code internal} segment is refused before it is proxied anywhere.
 *
 * <p>A {@link GlobalFilter} (not a per-route filter) so it applies to every route, including any
 * future one, without editing {@code GatewayConfig}. Ordered to run after {@link
 * TrustedClientIpForwardingFilter} (so the canonicalized {@code X-Real-IP} is available for the
 * denial log) but well before any route-scoped filter such as {@code AuthenticationFilter} — no
 * point validating a JWT for a request that is about to be refused, and legitimate
 * service-to-service {@code /internal/} calls never traverse the gateway in the first place, so
 * they are unaffected.
 *
 * <p>Returns {@code 404}, not {@code 403} — a {@code 403} confirms to a prober that a resource
 * exists behind a permission check; {@code 404} does not confirm the surface exists at all.
 */
@Component
public class InternalPathDenyFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(InternalPathDenyFilter.class);
    private static final String INTERNAL_SEGMENT = "internal";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String normalizedPath = GatewayPathNormalizer.normalize(request.getURI().getPath());

        if (containsInternalSegment(normalizedPath)) {
            String sourceIp = firstNonBlank(
                    request.getHeaders().getFirst("X-Real-IP"),
                    request.getHeaders().getFirst("X-Forwarded-For"),
                    request.getRemoteAddress() != null && request.getRemoteAddress().getAddress() != null
                            ? request.getRemoteAddress().getAddress().getHostAddress() : null);
            log.warn("Denied external request to internal path [{}] from source IP [{}]", normalizedPath, sourceIp);
            exchange.getResponse().setStatusCode(HttpStatus.NOT_FOUND);
            return exchange.getResponse().setComplete();
        }

        return chain.filter(exchange);
    }

    private boolean containsInternalSegment(String normalizedPath) {
        for (String segment : normalizedPath.split("/")) {
            if (segment.equalsIgnoreCase(INTERNAL_SEGMENT)) {
                return true;
            }
        }
        return false;
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return "unknown";
    }

    @Override
    public int getOrder() {
        // After TrustedClientIpForwardingFilter (HIGHEST_PRECEDENCE + 20) so X-Real-IP is
        // canonicalized before we log it; still far ahead of any route-scoped filter (those start
        // at order ~1) so this costs nothing downstream when it denies.
        return Ordered.HIGHEST_PRECEDENCE + 21;
    }
}
