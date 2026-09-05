package com.nilechainlabs.apigateway.filter;

import com.nilechainlabs.apigateway.client.AuthenticationServiceClient;
import com.nilechainlabs.apigateway.security.SseTicketStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class AuthenticationFilterTest {

    private AuthenticationServiceClient authClient;
    private SseTicketStore ticketStore;
    private AuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        authClient = mock(AuthenticationServiceClient.class);
        ticketStore = mock(SseTicketStore.class);
        filter = new AuthenticationFilter(authClient, ticketStore);
    }

    @Test
    void missingAuthorizationReturnsUnauthorizedForProtectedRoute() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/users").build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        GatewayFilterChain chain = ex -> Mono.empty();

        filter.apply(new AuthenticationFilter.Config())
                .filter(exchange, chain)
                .block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void malformedAuthorizationHeaderReturnsUnauthorized() {
        MockServerHttpRequest request = MockServerHttpRequest
                .get("/api/v1/users")
                .header(HttpHeaders.AUTHORIZATION, "Token abc")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        GatewayFilterChain chain = ex -> Mono.empty();

        filter.apply(new AuthenticationFilter.Config())
                .filter(exchange, chain)
                .block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void loginPathIsPublic() {
        MockServerHttpRequest request = MockServerHttpRequest
                .method(HttpMethod.POST, "/api/v1/auth/login")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        final boolean[] chainCalled = {false};
        GatewayFilterChain chain = ex -> {
            chainCalled[0] = true;
            return Mono.empty();
        };

        filter.apply(new AuthenticationFilter.Config())
                .filter(exchange, chain)
                .block();

        assertThat(chainCalled[0]).isTrue();
        assertThat(exchange.getResponse().getStatusCode()).isNull();
    }

    // A path that merely CONTAINS a public route as a substring must not inherit public treatment.
    @Test
    void pathContainingButNotEqualToPublicRouteIsRejected() {
        MockServerHttpRequest request = MockServerHttpRequest
                .get("/api/v1/secure/api/v1/auth/login")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        GatewayFilterChain chain = ex -> Mono.empty();

        filter.apply(new AuthenticationFilter.Config())
                .filter(exchange, chain)
                .block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    // At least three encodings of "contains but does not equal" must be rejected.

    @Test
    void literalDotDotTraversalDoesNotBypassAuth() {
        MockServerHttpRequest request = MockServerHttpRequest
                .get("/api/v1/auth/login/../../admin/users")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        GatewayFilterChain chain = ex -> Mono.empty();

        filter.apply(new AuthenticationFilter.Config())
                .filter(exchange, chain)
                .block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void percentEncodedDotDotTraversalDoesNotBypassAuth() {
        MockServerHttpRequest request = MockServerHttpRequest
                .get("/api/v1/auth/login/%2e%2e/%2e%2e/admin/users")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        GatewayFilterChain chain = ex -> Mono.empty();

        filter.apply(new AuthenticationFilter.Config())
                .filter(exchange, chain)
                .block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void doubleSlashFormDoesNotBypassAuth() {
        MockServerHttpRequest request = MockServerHttpRequest
                .get("/api/v1/users//api/v1/auth/login")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        GatewayFilterChain chain = ex -> Mono.empty();

        filter.apply(new AuthenticationFilter.Config())
                .filter(exchange, chain)
                .block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    // ── Immediate mid-session lockout: authentication-service answers /auth/validate with a
    // structured 403 (errorCode ACCOUNT_*) when the token's owner was suspended/deactivated/
    // deleted. The gateway must forward that status+body verbatim so the frontend can show its
    // blocking "account disabled" dialog instead of the generic session-expired flow. ─────────

    @Test
    void accountBlockedErrorFromAuthServiceIsForwardedVerbatim() {
        String authServiceBody = "{\"status\":403,\"error\":\"Forbidden\","
                + "\"message\":\"Your account has been suspended by an administrator.\","
                + "\"errorCode\":\"ACCOUNT_SUSPENDED\",\"timestamp\":\"2026-08-24T00:00:00Z\"}";
        WebClientResponseException authResponse = WebClientResponseException.create(
                HttpStatus.FORBIDDEN.value(), HttpStatus.FORBIDDEN.getReasonPhrase(),
                null, authServiceBody.getBytes(), null);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/users").build());

        filter.forwardValidationErrorOrReject(exchange, authResponse).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(exchange.getResponse().getHeaders().getContentType())
                .isEqualTo(MediaType.APPLICATION_JSON);
        assertThat(exchange.getResponse().getBodyAsString().block()).isEqualTo(authServiceBody);
    }

    @Test
    void deactivatedAccountErrorFromAuthServiceIsForwardedVerbatim() {
        String authServiceBody = "{\"status\":403,\"error\":\"Forbidden\","
                + "\"message\":\"Your account has been deactivated by an administrator.\","
                + "\"errorCode\":\"ACCOUNT_INACTIVE\"}";
        WebClientResponseException authResponse = WebClientResponseException.create(
                HttpStatus.FORBIDDEN.value(), HttpStatus.FORBIDDEN.getReasonPhrase(),
                null, authServiceBody.getBytes(), null);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/users").build());

        filter.forwardValidationErrorOrReject(exchange, authResponse).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(exchange.getResponse().getBodyAsString().block()).contains("ACCOUNT_INACTIVE");
    }

    @Test
    void plainInvalidTokenErrorKeepsBareUnauthorizedBehavior() {
        WebClientResponseException invalidToken = WebClientResponseException.create(
                HttpStatus.UNAUTHORIZED.value(), HttpStatus.UNAUTHORIZED.getReasonPhrase(),
                null, "Invalid or expired token: signature mismatch".getBytes(), null);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/users").build());

        filter.forwardValidationErrorOrReject(exchange, invalidToken).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        // Historical behavior is a bare status with no forwarded body.
        assertThat(exchange.getResponse().getHeaders().getContentType()).isNull();
    }
}
