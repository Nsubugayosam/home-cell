package com.nilechainlabs.apigateway.filter;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import reactor.core.publisher.Mono;

import static org.assertj.core.api.Assertions.assertThat;

class InternalPathDenyFilterTest {

    private final InternalPathDenyFilter filter = new InternalPathDenyFilter();

    @Test
    void plainInternalSegmentIsDenied() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/audit/internal/resilience/circuit-breakers").build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        final boolean[] chainCalled = {false};
        GatewayFilterChain chain = ex -> {
            chainCalled[0] = true;
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertThat(chainCalled[0]).isFalse();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void percentEncodedInternalSegmentIsDenied() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/audit/%69nternal/resilience").build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        GatewayFilterChain chain = ex -> Mono.empty();

        filter.filter(exchange, chain).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void mixedCaseInternalSegmentIsDenied() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/audit/INTERNAL/resilience").build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        GatewayFilterChain chain = ex -> Mono.empty();

        filter.filter(exchange, chain).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void unrelatedPathContainingInternalAsSubstringOfAnotherWordIsAllowed() {
        // "internalization" must not match — only an exact "internal" path segment does.
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/users/internalization-settings").build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        final boolean[] chainCalled = {false};
        GatewayFilterChain chain = ex -> {
            chainCalled[0] = true;
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertThat(chainCalled[0]).isTrue();
        assertThat(exchange.getResponse().getStatusCode()).isNull();
    }

    @Test
    void nonInternalPathPassesThrough() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/users/123").build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        final boolean[] chainCalled = {false};
        GatewayFilterChain chain = ex -> {
            chainCalled[0] = true;
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertThat(chainCalled[0]).isTrue();
        assertThat(exchange.getResponse().getStatusCode()).isNull();
    }
}
