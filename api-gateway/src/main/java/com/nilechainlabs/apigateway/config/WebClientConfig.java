package com.nilechainlabs.apigateway.config;

import io.netty.channel.ChannelOption;
import io.netty.handler.timeout.ReadTimeoutHandler;
import io.netty.handler.timeout.WriteTimeoutHandler;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

@Configuration
public class WebClientConfig {

    /**
     * Plain (non-load-balanced) builder — backs calls made against a concrete, already-resolved
     * URI: {@code PlatformOpsController}'s per-instance health/circuit-breaker polling (it gets
     * the instance's URI from {@code ReactiveDiscoveryClient} itself) and anything else that isn't
     * addressing a service by its Eureka service id. {@code @Primary} so every existing unqualified
     * {@code WebClient.Builder} injection point keeps resolving to this one, unchanged, now that a
     * second builder bean exists.
     */
    @Bean
    @Primary
    public WebClient.Builder webClientBuilder() {
        return WebClient.builder().clientConnector(new ReactorClientHttpConnector(timedHttpClient()));
    }

    /**
     * Load-balanced builder — backs {@code AuthenticationServiceClient}, the gateway's one
     * sanctioned internal call to another platform service ({@code authentication-service}'s
     * {@code /auth/validate}). {@code @LoadBalanced} lets the request's authority be a logical
     * Eureka service id (e.g. {@code http://AUTHENTICATION-SERVICE/...}) instead of a fixed
     * hostname, resolved the same way {@code GatewayConfig}'s {@code lb://AUTHENTICATION-SERVICE}
     * routes already are — so this call scales with authentication-service the same way the
     * proxied routes do, instead of always hitting one fixed host regardless of instance count.
     */
    @Bean
    @LoadBalanced
    public WebClient.Builder loadBalancedWebClientBuilder() {
        return WebClient.builder().clientConnector(new ReactorClientHttpConnector(timedHttpClient()));
    }

    // None of these direct calls (proxied routes are bounded by GatewayConfig's own TimeLimiter
    // instead) should be allowed to hang a gateway request thread indefinitely on a stalled
    // downstream — same timeouts for both builders above.
    private HttpClient timedHttpClient() {
        return HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 3_000)
                .responseTimeout(Duration.ofSeconds(5))
                .doOnConnected(conn -> conn
                        .addHandlerLast(new ReadTimeoutHandler(5, TimeUnit.SECONDS))
                        .addHandlerLast(new WriteTimeoutHandler(5, TimeUnit.SECONDS)));
    }
}
