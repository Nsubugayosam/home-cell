package com.nilechainlabs.apigateway.config;

import com.nilechainlabs.apigateway.security.JwtClaimsSupport;
import io.jsonwebtoken.Claims;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import reactor.core.publisher.Mono;

/**
 * {@code userKeyResolver} keys authenticated calls by principal and unauthenticated ones by client
 * IP. The two {@link InMemoryRateLimiter} beans below are the buckets {@code GatewayConfig} attaches
 * to routes — this class only builds them; wiring onto specific routes lives in {@code GatewayConfig}
 * so the route-to-bucket mapping stays reviewable in one place.
 *
 * <p><b>Per-JVM, not distributed</b> — see {@link InMemoryRateLimiter} javadoc. Documented here
 * again because it is the load-bearing fact about this control: per-JVM limits multiply by replica
 * count, which is a different control than "N requests per second, platform-wide."
 */
@Configuration
public class RateLimiterConfig {

    private static final Logger logger = LoggerFactory.getLogger(RateLimiterConfig.class);

    @Value("${spring.security.oauth2.resourceserver.jwt.secret-key}")
    private String jwtSecret;

    @Bean
    @Primary
    public KeyResolver userKeyResolver() {
        return exchange -> {
            String authHeader = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);

            if (authHeader != null && authHeader.startsWith("Bearer ")) {
                String token = authHeader.substring(7);
                try {
                    Claims claims = JwtClaimsSupport.parse(token, jwtSecret).getPayload();

                    String userId = claims.get("userId", String.class);
                    if (userId != null && !userId.isEmpty()) {
                        return Mono.just(userId);
                    }
                } catch (Exception e) {
                    // Suppress or log debug information. Avoid printing stack traces to prevent logs bloat.
                    logger.debug("Failed to parse JWT for rate limiting: {}", e.getMessage());
                }
            }

            // The unauthenticated fallback must use the CANONICAL client IP —
            // TrustedClientIpForwardingFilter has already run (it's ordered ahead of every
            // route-scoped filter) and set X-Real-IP to the true client IP when the direct peer
            // is a trusted proxy, or to the peer IP itself otherwise. Reading raw
            // getRemoteAddress() here would key on the proxy's IP once a TLS reverse proxy sits
            // in front of the gateway, collapsing every caller behind it onto one bucket.
            String ipAddress = exchange.getRequest().getHeaders().getFirst("X-Real-IP");
            if (ipAddress == null || ipAddress.isBlank()) {
                ipAddress = exchange.getRequest().getRemoteAddress() != null
                        ? exchange.getRequest().getRemoteAddress().getAddress().getHostAddress()
                        : "unknown-ip";
            }
            return Mono.just(ipAddress);
        };
    }

    /** General authenticated-traffic bucket: generous enough that a normal UI session never
     *  trips it, still bounded so one caller can't saturate the request-reply path.
     *  {@code @Primary} because Spring Cloud Gateway's own auto-configured {@code
     *  RequestRateLimiterGatewayFilterFactory} bean wants exactly one {@code RateLimiter} to
     *  autowire — unused by this class (every route here wires its bucket explicitly via {@code
     *  .setRateLimiter(...)} in GatewayConfig) but still needs to resolve unambiguously for that
     *  auto-configuration to boot with more than one candidate bean on the classpath. */
    @Bean
    @Primary
    public InMemoryRateLimiter defaultRateLimiter() {
        return new InMemoryRateLimiter(30, 60);
    }

    /** {@code /auth/login} only — the free credential-stuffing target. Deliberately the tightest
     *  bucket: 1 request/second sustained, burst of 5. */
    @Bean
    public InMemoryRateLimiter authLoginRateLimiter() {
        return new InMemoryRateLimiter(1, 5);
    }
}
