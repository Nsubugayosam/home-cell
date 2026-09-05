package com.nilechainlabs.apigateway.security;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Short-lived, single-use exchange for the {@code ?ticket=} query param the SSE carve-out in
 * {@code AuthenticationFilter} accepts. A raw JWT could exceed Reactor-Netty's default 4096-byte
 * {@code maxInitialLineLength} for users with a large {@code authorities}/{@code roles} claim set,
 * producing a 414 before {@code AuthenticationFilter} ever ran. A ticket is a small random value
 * with no embedded claims, so the URL stays short regardless of how many permissions the user holds.
 *
 * <p>{@code SseTicketController} mints a ticket for the caller's already-validated JWT (via a
 * normal header-authenticated request); the SSE subscribe request then presents {@code ?ticket=}
 * instead of the raw token, and {@code AuthenticationFilter} redeems it here to recover the real
 * JWT before proceeding exactly as it did before (authentication-service validation, re-attaching
 * the bearer header downstream).
 *
 * <p>In-memory and single-instance by design, matching the current no-replica deployment topology.
 * Would need to move to a shared store (e.g. Redis) if api-gateway is ever horizontally scaled.
 */
@Component
public class SseTicketStore {

    private static final Duration TTL = Duration.ofSeconds(30);
    private static final int TOKEN_BYTES = 32;

    private final SecureRandom secureRandom = new SecureRandom();
    private final ConcurrentHashMap<String, Entry> tickets = new ConcurrentHashMap<>();

    public String issue(String jwt) {
        String ticket = generateTicket();
        tickets.put(ticket, new Entry(jwt, Instant.now().plus(TTL)));
        return ticket;
    }

    /** Single-use: a redeemed ticket (found or not, expired or not) is always removed. */
    public Optional<String> redeem(String ticket) {
        if (ticket == null) {
            return Optional.empty();
        }
        Entry entry = tickets.remove(ticket);
        if (entry == null || Instant.now().isAfter(entry.expiresAt())) {
            return Optional.empty();
        }
        return Optional.of(entry.jwt());
    }

    public long ttlSeconds() {
        return TTL.toSeconds();
    }

    /** Sweeps tickets that were minted but never redeemed (e.g. the frontend fetched one and
     *  then never opened the EventSource) so the map doesn't grow unbounded. */
    @Scheduled(initialDelay = 60_000, fixedDelay = 60_000)
    @SchedulerLockExempt(reason = "per-instance in-memory SSE ticket map — each replica must evict only "
            + "the tickets it itself minted; locking would leave other replicas' unredeemed tickets to "
            + "grow unbounded")
    void evictExpired() {
        Instant now = Instant.now();
        tickets.entrySet().removeIf(e -> now.isAfter(e.getValue().expiresAt()));
    }

    private String generateTicket() {
        byte[] bytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private record Entry(String jwt, Instant expiresAt) {}
}
