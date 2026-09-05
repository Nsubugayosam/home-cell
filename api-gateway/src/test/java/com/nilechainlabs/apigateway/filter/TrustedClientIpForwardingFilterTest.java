package com.nilechainlabs.apigateway.filter;

import java.net.InetSocketAddress;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import reactor.core.publisher.Mono;

class TrustedClientIpForwardingFilterTest {

    @Test
    void keepsForwardedChainWhenPeerIsTrusted() {
        TrustedClientIpForwardingFilter filter = new TrustedClientIpForwardingFilter("10.0.0.0/8");

        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/users")
                .remoteAddress(new InetSocketAddress("10.1.2.3", 4567))
                .header("X-Forwarded-For", "203.0.113.7, 10.1.2.3")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        final HttpHeaders[] capturedHeaders = new HttpHeaders[1];
        GatewayFilterChain chain = ex -> {
            capturedHeaders[0] = ex.getRequest().getHeaders();
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertThat(capturedHeaders[0].getFirst("X-Forwarded-For")).isEqualTo("203.0.113.7, 10.1.2.3");
        assertThat(capturedHeaders[0].getFirst("X-Real-IP")).isEqualTo("203.0.113.7");
        assertThat(capturedHeaders[0].getFirst("X-Client-IP")).isEqualTo("203.0.113.7");
    }

    @Test
    void overwritesSpoofedForwardedHeadersWhenPeerIsUntrusted() {
        TrustedClientIpForwardingFilter filter = new TrustedClientIpForwardingFilter("10.0.0.0/8");

        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/users")
                .remoteAddress(new InetSocketAddress("198.51.100.9", 4567))
                .header("X-Forwarded-For", "1.2.3.4")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        final HttpHeaders[] capturedHeaders = new HttpHeaders[1];
        GatewayFilterChain chain = ex -> {
            capturedHeaders[0] = ex.getRequest().getHeaders();
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertThat(capturedHeaders[0].getFirst("X-Forwarded-For")).isEqualTo("198.51.100.9");
        assertThat(capturedHeaders[0].getFirst("X-Real-IP")).isEqualTo("198.51.100.9");
        assertThat(capturedHeaders[0].getFirst("X-Client-IP")).isEqualTo("198.51.100.9");
    }
}
