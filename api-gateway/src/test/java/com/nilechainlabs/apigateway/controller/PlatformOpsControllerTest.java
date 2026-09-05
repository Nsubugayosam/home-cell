package com.nilechainlabs.apigateway.controller;

import com.nilechainlabs.apigateway.client.AuthenticationServiceClient;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.client.discovery.ReactiveDiscoveryClient;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PlatformOpsControllerTest {

    private ReactiveDiscoveryClient discoveryClient;
    private WebClient.Builder webClientBuilder;
    private AuthenticationServiceClient authClient;
    private CircuitBreakerRegistry circuitBreakerRegistry;
    private WebClient webClient;

    @BeforeEach
    void setUp() {
        discoveryClient = mock(ReactiveDiscoveryClient.class);
        webClientBuilder = mock(WebClient.Builder.class);
        authClient = mock(AuthenticationServiceClient.class);
        circuitBreakerRegistry = mock(CircuitBreakerRegistry.class);
        webClient = mock(WebClient.class);

        when(webClientBuilder.build()).thenReturn(webClient);
    }

    private PlatformOpsController controller() {
        return new PlatformOpsController(discoveryClient, webClientBuilder, authClient, circuitBreakerRegistry, "api-gateway");
    }

    @Test
    void missingBearerTokenReturnsUnauthorized() {
        ServerHttpRequest request = MockServerHttpRequest.get("/api/v1/admin/platform-health").build();
        var response = controller().getPlatformHealth(request).block();

        assertThat(response).isNotNull();
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody()).isEqualTo(Map.of("message", "Authentication required"));
    }

    @Test
    void malformedBearerHeaderReturnsUnauthorized() {
        ServerHttpRequest request = MockServerHttpRequest
                .get("/api/v1/admin/platform-health")
                .header(HttpHeaders.AUTHORIZATION, "Token abc")
                .build();

        var response = controller().getPlatformHealth(request).block();

        assertThat(response).isNotNull();
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void validTokenWithoutRequiredAuthorityReturnsForbidden() {
        when(authClient.validate(anyString())).thenReturn(Mono.just(Map.of(
                "authorities", List.of("NOTIFICATION:VIEW_OWN"))));

        ServerHttpRequest request = MockServerHttpRequest
                .get("/api/v1/admin/platform-health")
                .header(HttpHeaders.AUTHORIZATION, "Bearer token-123")
                .build();

        var response = controller().getPlatformHealth(request).block();

        assertThat(response).isNotNull();
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).isEqualTo(Map.of("message", "Requires SYSTEM_CONFIG:VIEW"));
    }
}
