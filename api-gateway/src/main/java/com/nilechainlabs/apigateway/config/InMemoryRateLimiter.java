package com.nilechainlabs.apigateway.config;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.cloud.gateway.filter.ratelimit.RateLimiter;
import org.springframework.cloud.gateway.support.StatefulConfigurable;

import reactor.core.publisher.Mono;

/**
 * A per-JVM token bucket, one instance per distinct bucket policy (default / auth-login — see
 * {@code GatewayConfig}), keyed by whatever {@link org.springframework.cloud.gateway.filter.ratelimit.KeyResolver}
 * resolves (principal or client IP). Spring Cloud Gateway ships {@code RedisRateLimiter} out of the
 * box and nothing else, and this platform has no Redis.
 *
 * <p><b>Per-JVM, not distributed:</b> state lives in this process's heap only. With N gateway
 * replicas behind a load balancer, the effective limit for a given key is up to N × the configured
 * rate, not the configured rate itself. Correct today (the gateway runs as a single instance);
 * revisit with a shared store (Redis) before running more than one replica.
 */
public class InMemoryRateLimiter implements RateLimiter<InMemoryRateLimiter.Config>, StatefulConfigurable<InMemoryRateLimiter.Config> {

    /** How often a stale-bucket sweep runs, expressed as "roughly 1 in N calls" rather than a
     *  background thread — keeps this class free of any lifecycle (start/stop) to manage. */
    private static final int SWEEP_PROBABILITY_DENOMINATOR = 2000;
    private static final long STALE_BUCKET_TTL_MILLIS = 10 * 60 * 1000L;

    private final double replenishRatePerSecond;
    private final long burstCapacity;
    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    /**
     * @param replenishRatePerSecond steady-state tokens added per second (the sustained rate)
     * @param burstCapacity maximum tokens a key can accumulate (the burst allowance)
     */
    public InMemoryRateLimiter(double replenishRatePerSecond, long burstCapacity) {
        if (replenishRatePerSecond <= 0 || burstCapacity <= 0) {
            throw new IllegalArgumentException("replenishRatePerSecond and burstCapacity must both be positive");
        }
        this.replenishRatePerSecond = replenishRatePerSecond;
        this.burstCapacity = burstCapacity;
    }

    @Override
    public Mono<Response> isAllowed(String routeId, String id) {
        if (ThreadLocalRandom.current().nextInt(SWEEP_PROBABILITY_DENOMINATOR) == 0) {
            sweepStaleBuckets();
        }

        Bucket bucket = buckets.computeIfAbsent(id, key -> new Bucket(burstCapacity));
        boolean allowed;
        long remaining;
        synchronized (bucket) {
            bucket.refill(replenishRatePerSecond, burstCapacity);
            if (bucket.tokens >= 1) {
                bucket.tokens -= 1;
                allowed = true;
            } else {
                allowed = false;
            }
            remaining = (long) bucket.tokens;
            bucket.lastAccessEpochMillis.set(System.currentTimeMillis());
        }

        Map<String, String> headers = Map.of(
                "X-RateLimit-Remaining", String.valueOf(Math.max(remaining, 0)),
                "X-RateLimit-Burst-Capacity", String.valueOf(burstCapacity),
                "X-RateLimit-Replenish-Rate", String.valueOf(replenishRatePerSecond));
        if (!allowed) {
            // Retry-After: how long until at least one token is available, rounded up.
            long retryAfterSeconds = Math.max(1, (long) Math.ceil(1.0 / replenishRatePerSecond));
            headers = Map.of(
                    "X-RateLimit-Remaining", "0",
                    "X-RateLimit-Burst-Capacity", String.valueOf(burstCapacity),
                    "X-RateLimit-Replenish-Rate", String.valueOf(replenishRatePerSecond),
                    "Retry-After", String.valueOf(retryAfterSeconds));
        }
        return Mono.just(new Response(allowed, headers));
    }

    private void sweepStaleBuckets() {
        long cutoff = System.currentTimeMillis() - STALE_BUCKET_TTL_MILLIS;
        buckets.entrySet().removeIf(e -> e.getValue().lastAccessEpochMillis.get() < cutoff);
    }

    @Override
    public Map<String, Config> getConfig() {
        // This implementation is wired per-bucket-policy in GatewayConfig (one bean instance per
        // policy, its rate/burst fixed at construction) rather than through Spring Cloud Gateway's
        // per-route YAML `args:` config resolution — so there is no per-route Config to expose here.
        return Map.of();
    }

    @Override
    public Class<Config> getConfigClass() {
        return Config.class;
    }

    @Override
    public Config newConfig() {
        return new Config();
    }

    /** Unused placeholder — see {@link #getConfig()} javadoc. */
    public static class Config {
    }

    private static final class Bucket {
        private double tokens;
        private long lastRefillEpochNanos = System.nanoTime();
        private final AtomicLong lastAccessEpochMillis = new AtomicLong(System.currentTimeMillis());

        private Bucket(long initialTokens) {
            this.tokens = initialTokens;
        }

        /** Caller must hold the monitor on {@code this} bucket. */
        private void refill(double replenishRatePerSecond, long burstCapacity) {
            long now = System.nanoTime();
            double elapsedSeconds = Math.max(0, now - lastRefillEpochNanos) / 1_000_000_000.0;
            lastRefillEpochNanos = now;
            tokens = Math.min(burstCapacity, tokens + elapsedSeconds * replenishRatePerSecond);
        }
    }
}
