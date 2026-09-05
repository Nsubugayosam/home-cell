package com.nilechainlabs.apigateway.filter;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.server.ServerWebExchange;

import com.nilechainlabs.apigateway.client.AuthenticationServiceClient;
import com.nilechainlabs.apigateway.security.SseTicketStore;

import reactor.core.publisher.Mono;

/**
 * Delegates authentication to authentication-service's {@code /auth/validate} endpoint for every
 * route not on the public allowlist, then forwards the resolved identity downstream as headers.
 */
@Component
public class AuthenticationFilter extends AbstractGatewayFilterFactory<AuthenticationFilter.Config> {

    private static final String HEADER_USER_ID = "X-User-ID";

    /**
     * Closed allowlist of routes reachable with no token at all, kept as one reviewable constant
     * rather than inferred from scattered string literals. Matched with exact equality against the
     * decoded, dot-segment-resolved path from {@link GatewayPathNormalizer} — never {@code contains}
     * — so a path that merely embeds one of these as a substring is not granted public treatment.
     */
    private static final List<String> PUBLIC_AUTH_PATHS = List.of(
            "/api/v1/auth/login", "/api/v1/auth/public/signup",
            "/api/v1/auth/verify-otp", "/api/v1/auth/resend-otp");

    /** The browser {@code EventSource} API cannot set custom headers, so it cannot send
     *  {@code Authorization: Bearer <token>} — this is the one path allowed to authenticate via a
     *  query parameter instead. The query param is a {@code ?ticket=} — a short-lived, single-use
     *  opaque value minted by {@code SseTicketController} and redeemed here via
     *  {@link SseTicketStore}, not the raw JWT itself, so URL length doesn't depend on how many
     *  permissions the user holds. */
    private static final String SSE_PATH_PREFIX = "/api/v1/notifications/sse/";

    private static final Logger log = Logger.getLogger(AuthenticationFilter.class.getName());

    private final AuthenticationServiceClient authClient;
    private final SseTicketStore ticketStore;

    public AuthenticationFilter(AuthenticationServiceClient authClient, SseTicketStore ticketStore) {
        super(Config.class);
        this.authClient = authClient;
        this.ticketStore = ticketStore;
    }

    @Override
    public GatewayFilter apply(Config config) {
        return (exchange, chain) -> {
            ServerHttpRequest request = exchange.getRequest();
            // Decode + resolve dot-segments/double-slashes BEFORE any public-path decision is
            // made, so an encoded or traversal-bearing path can't be mistaken for a literal public
            // route (or vice versa). The raw request forwarded downstream is untouched — this
            // normalized value is only ever used for this filter's own decision.
            String path = GatewayPathNormalizer.normalize(request.getURI().getPath());

            if (isPublicEndpoint(path)) {
                return chain.filter(exchange);
            }

            boolean headerPresent = request.getHeaders().containsKey(HttpHeaders.AUTHORIZATION);
            String token = headerPresent
                    ? extractBearerToken(request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION))
                    : (path.startsWith(SSE_PATH_PREFIX) ? redeemSseTicket(request) : null);

            if (token == null) {
                return onError(exchange,
                        headerPresent ? "Malformed Authorization Header" : "Authentication Required",
                        HttpStatus.UNAUTHORIZED);
            }

            String forwardedToken = token;
            return authClient.validate(forwardedToken)
                    .flatMap(v -> {
                        ServerHttpRequest.Builder mutated = mutateRequestWithIdentityHeaders(exchange, v).mutate();
                        // The token arrived via query param (EventSource) — downstream services
                        // still validate their own JWT independently (oauth2ResourceServer), so
                        // they need a real Authorization header regardless of how it got here.
                        if (!headerPresent) {
                            mutated.header(HttpHeaders.AUTHORIZATION, "Bearer " + forwardedToken);
                        }
                        return chain.filter(exchange.mutate().request(mutated.build()).build());
                    })
                    .onErrorResume(WebClientResponseException.class,
                            e -> forwardValidationErrorOrReject(exchange, e));
        };
    }

    private String extractBearerToken(String authHeader) {
        return authHeader != null && authHeader.startsWith("Bearer ") ? authHeader.substring(7) : null;
    }

    private String firstQueryParam(ServerHttpRequest request, String name) {
        List<String> values = request.getQueryParams().get(name);
        return values != null && !values.isEmpty() && !values.get(0).isBlank() ? values.get(0) : null;
    }

    private String redeemSseTicket(ServerHttpRequest request) {
        String ticket = firstQueryParam(request, "ticket");
        return ticket != null ? ticketStore.redeem(ticket).orElse(null) : null;
    }

    private ServerHttpRequest mutateRequestWithIdentityHeaders(ServerWebExchange exchange, Map<?, ?> identity) {
        ServerHttpRequest.Builder builder = exchange.getRequest().mutate();
        putHeader(builder, HEADER_USER_ID, identity.get("userId"));
        return builder.build();
    }

    private void putHeader(ServerHttpRequest.Builder builder, String headerName, Object value) {
        builder.headers(headers -> headers.remove(headerName));
        if (value != null) {
            String text = String.valueOf(value).trim();
            if (!text.isEmpty()) {
                builder.header(headerName, text);
            }
        }
    }

    private boolean isPublicEndpoint(String normalizedPath) {
        return PUBLIC_AUTH_PATHS.stream().anyMatch(normalizedPath::equals);
    }

    private Mono<Void> onError(ServerWebExchange exchange, String message, HttpStatus status) {
        log.warning("Gateway auth filter error: " + message);
        exchange.getResponse().setStatusCode(status);
        return exchange.getResponse().setComplete();
    }

    /**
     * authentication-service rejected the delegated {@code /auth/validate} call. A plain invalid/
     * expired token keeps the historical empty-401 behavior, but authentication-service answers
     * with a structured {@code ErrorResponse} carrying an {@code ACCOUNT_*} errorCode when the
     * token's owner was suspended/deactivated/deleted mid-session. Forwarding that status+body
     * verbatim lets the frontend raise its blocking "account disabled" dialog with a real
     * explanation instead of the generic session-expired flow — while still refusing to proxy the
     * request downstream.
     */
    Mono<Void> forwardValidationErrorOrReject(ServerWebExchange exchange, WebClientResponseException e) {
        String body = e.getResponseBodyAsString();
        if (body != null && body.contains("\"errorCode\":\"ACCOUNT_")) {
            log.warning("Gateway auth filter: account blocked by authentication-service (status " + e.getStatusCode().value() + ")");
            ServerHttpResponse response = exchange.getResponse();
            response.setStatusCode(e.getStatusCode());
            response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
            DataBuffer buffer = response.bufferFactory()
                    .wrap(body.getBytes(StandardCharsets.UTF_8));
            return response.writeWith(Mono.just(buffer));
        }
        return onError(exchange, "Authentication Failed", HttpStatus.UNAUTHORIZED);
    }

    public static class Config {}
}
