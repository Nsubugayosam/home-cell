package com.nilechainlabs.apigateway.controller;

import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import com.nilechainlabs.apigateway.client.AuthenticationServiceClient;
import com.nilechainlabs.apigateway.security.SseTicketStore;

import reactor.core.publisher.Mono;

/**
 * Mints the short-lived {@code ?ticket=} value the SSE carve-out in {@code AuthenticationFilter}
 * accepts in place of a raw JWT — see {@link SseTicketStore}'s javadoc for why.
 *
 * <p><b>Authorization note:</b> served locally by the gateway, not proxied through a
 * {@code GatewayConfig} route (path {@code /api/v1/gateway/**} is deliberately unclaimed by any
 * route predicate), so {@code AuthenticationFilter} never runs for it — same situation as
 * {@link PlatformOpsController}, and the same fix: this endpoint validates the caller's bearer
 * token itself, exactly the way {@code AuthenticationFilter} does for every proxied route, before
 * issuing a ticket for it. A normal authenticated POST (real {@code Authorization} header, not a
 * query param) — only the subsequent {@code EventSource} request needs the ticket carve-out.
 */
@RestController
@RequestMapping("/api/v1/gateway/sse-ticket")
public class SseTicketController {

    private final AuthenticationServiceClient authClient;
    private final SseTicketStore ticketStore;

    public SseTicketController(AuthenticationServiceClient authClient, SseTicketStore ticketStore) {
        this.authClient = authClient;
        this.ticketStore = ticketStore;
    }

    @PostMapping
    public Mono<ResponseEntity<Object>> issueTicket(ServerHttpRequest request) {
        String authHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        String token = authHeader != null && authHeader.startsWith("Bearer ") ? authHeader.substring(7) : null;
        if (token == null) {
            return Mono.just(unauthorized("Authentication required"));
        }

        String validatedToken = token;

        return authClient.validate(validatedToken)
                .map(identity -> {
                    String ticket = ticketStore.issue(validatedToken);
                    return ResponseEntity.ok((Object) Map.of(
                            "ticket", ticket,
                            "expiresInSeconds", ticketStore.ttlSeconds()));
                })
                .onErrorResume(WebClientResponseException.class,
                        e -> Mono.just(unauthorized("Authentication failed")));
    }

    private ResponseEntity<Object> unauthorized(String message) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", message));
    }
}
