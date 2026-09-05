package com.nilechainlabs.apigateway.config;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.ratelimit.RateLimiter;

import static org.assertj.core.api.Assertions.assertThat;

class InMemoryRateLimiterTest {

    @Test
    void allowsUpToBurstCapacityThenDenies() {
        InMemoryRateLimiter limiter = new InMemoryRateLimiter(1, 3);

        for (int i = 0; i < 3; i++) {
            RateLimiter.Response response = limiter.isAllowed("routeA", "keyA").block();
            assertThat(response.isAllowed()).as("request #%d should be within burst capacity", i + 1).isTrue();
        }

        RateLimiter.Response fourth = limiter.isAllowed("routeA", "keyA").block();
        assertThat(fourth.isAllowed()).isFalse();
    }

    @Test
    void deniedResponseCarriesRetryAfterHeader() {
        InMemoryRateLimiter limiter = new InMemoryRateLimiter(1, 1);

        limiter.isAllowed("routeA", "keyB").block(); // consumes the only token
        RateLimiter.Response denied = limiter.isAllowed("routeA", "keyB").block();

        assertThat(denied.isAllowed()).isFalse();
        assertThat(denied.getHeaders()).containsKey("Retry-After");
        assertThat(Long.parseLong(denied.getHeaders().get("Retry-After"))).isGreaterThanOrEqualTo(1);
    }

    @Test
    void distinctKeysHaveIndependentBuckets() {
        InMemoryRateLimiter limiter = new InMemoryRateLimiter(1, 1);

        assertThat(limiter.isAllowed("routeA", "user-1").block().isAllowed()).isTrue();
        assertThat(limiter.isAllowed("routeA", "user-1").block().isAllowed()).isFalse();
        // A different key must not be affected by user-1 exhausting their bucket.
        assertThat(limiter.isAllowed("routeA", "user-2").block().isAllowed()).isTrue();
    }

    @Test
    void refillsOverTime() throws InterruptedException {
        InMemoryRateLimiter limiter = new InMemoryRateLimiter(20, 1); // 20 tokens/sec, burst 1

        assertThat(limiter.isAllowed("routeA", "keyC").block().isAllowed()).isTrue();
        assertThat(limiter.isAllowed("routeA", "keyC").block().isAllowed()).isFalse();

        Thread.sleep(100); // >= 1/20s, enough for at least one token to regenerate

        assertThat(limiter.isAllowed("routeA", "keyC").block().isAllowed()).isTrue();
    }

    @Test
    void rejectsNonPositiveConfiguration() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new InMemoryRateLimiter(0, 5))
                .isInstanceOf(IllegalArgumentException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new InMemoryRateLimiter(5, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
