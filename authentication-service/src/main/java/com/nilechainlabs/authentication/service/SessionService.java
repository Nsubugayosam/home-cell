package com.nilechainlabs.authentication.service;

import com.nilechainlabs.authentication.events.SuspiciousTokenReuseEvent;
import com.nilechainlabs.authentication.exception.RefreshTokenReuseDetectedException;
import com.nilechainlabs.authentication.kafka.EventPublisher;
import com.nilechainlabs.authentication.kafka.KafkaTopicConstants;
import com.nilechainlabs.authentication.model.auth_sessions;
import com.nilechainlabs.authentication.repository.auth_sessions_repository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

/**
 * Refresh-token lifecycle: issue → rotate → revoke, with reuse detection.
 *
 * The raw refresh token is an opaque 256-bit random value handed to the client
 * exactly once; only its SHA-256 hash is persisted. Rotation revokes the
 * presented token and issues a replacement. Presenting an already-revoked
 * token is treated as theft and kills every active session for that user.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SessionService {

    public static final String REASON_ROTATED = "ROTATED";
    public static final String REASON_LOGOUT = "LOGOUT";
    public static final String REASON_USER_REVOKED = "USER_REVOKED";
    public static final String REASON_PASSWORD_CHANGED = "PASSWORD_CHANGED";
    public static final String REASON_REUSE_DETECTED = "REUSE_DETECTED";
    public static final String REASON_MAX_ACTIVE_SESSIONS = "MAX_ACTIVE_SESSIONS";

    private static final SecureRandom RNG = new SecureRandom();
    private static final int MAX_ACTIVE_SESSIONS_DEFAULT = 3;

    private final auth_sessions_repository sessionsRepository;
    private final EventPublisher eventPublisher;

    @Value("${app.jwt.refresh-expiration-ms:604800000}") // 7 days
    private long refreshExpirationMs;

    @Value("${app.security.max-active-sessions:3}")
    private int maxActiveSessionsConfigured;

    public record IssuedSession(UUID sessionId, String rawRefreshToken) {}

    @Transactional
    public IssuedSession issue(UUID userId, String ipAddress, String userAgent) {
        int maxActiveSessions = resolveMaxActiveSessions();
        LocalDateTime now = LocalDateTime.now();
        List<auth_sessions> activeSessions = sessionsRepository.findByUserIdAndRevokedAtIsNullAndExpiresAtAfterOrderByIssuedAtDesc(
            userId, now);
        if (activeSessions.size() >= maxActiveSessions) {
            int sessionsToRevoke = activeSessions.size() - maxActiveSessions + 1;
            for (int i = activeSessions.size() - 1; i >= 0 && sessionsToRevoke > 0; i--) {
                auth_sessions oldestSession = activeSessions.get(i);
            oldestSession.setRevokedAt(now);
                oldestSession.setRevokedReason(REASON_MAX_ACTIVE_SESSIONS);
                sessionsRepository.save(oldestSession);
                sessionsToRevoke--;
            }
        }

        String raw = generateRawToken();
        auth_sessions session = auth_sessions.builder()
                .userId(userId)
                .refreshTokenHash(sha256(raw))
            .expiresAt(now.plusSeconds(refreshExpirationMs / 1000))
                .ipAddress(ipAddress)
                .userAgent(truncate(userAgent))
                .build();
        session = sessionsRepository.save(session);
        return new IssuedSession(session.getId(), raw);
    }

    /**
     * Rotate a refresh token. Returns the session row of the NEW session; the
     * caller mints the access token. Throws on invalid/expired/reused tokens.
     *
     * <p>{@code noRollbackFor} on the reuse-detection path only: Spring's default is to roll back
     * the whole transaction on any unchecked exception, which would silently undo the
     * {@code revokeAllForUser} write below the moment {@link RefreshTokenReuseDetectedException}
     * is thrown a few lines later — i.e. the "kill every session" security response would never
     * actually persist, even though the {@code SuspiciousTokenReuseEvent} claiming it happened
     * still gets published. Every other throw in this method happens before any write in the same
     * call, so plain rollback-on-exception is correct for those and is left alone.
     */
    @Transactional(noRollbackFor = RefreshTokenReuseDetectedException.class)
    public RotationResult rotate(String rawRefreshToken, String ipAddress, String userAgent) {
        auth_sessions current = sessionsRepository.findByRefreshTokenHash(sha256(rawRefreshToken))
                .orElseThrow(() -> new RuntimeException("Invalid refresh token"));

        if (current.getRevokedAt() != null) {
            // Reuse of a rotated/revoked token — assume theft, kill everything.
            int killed = sessionsRepository.revokeAllForUser(
                    current.getUserId(), null, REASON_REUSE_DETECTED, LocalDateTime.now());
            log.warn("Refresh token reuse detected for user {}; revoked {} active session(s)",
                    current.getUserId(), killed);
            // High-severity, workflow-consumable security signal (canonical token-theft signature).
            eventPublisher.publish(KafkaTopicConstants.AUTHENTICATION_EVENTS,
                    current.getUserId().toString(),
                    SuspiciousTokenReuseEvent.builder()
                            .userId(current.getUserId())
                            .sessionsRevoked(killed)
                            .ipAddress(ipAddress)
                            .userAgent(userAgent)
                            .detectedAt(java.time.Instant.now())
                            .build());
            throw new RefreshTokenReuseDetectedException(
                    "Refresh token reuse detected. All sessions revoked — please log in again.");
        }
        if (current.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new RuntimeException("Refresh token expired. Please log in again.");
        }

        String raw = generateRawToken();
        auth_sessions next = auth_sessions.builder()
                .userId(current.getUserId())
                .refreshTokenHash(sha256(raw))
                .expiresAt(LocalDateTime.now().plusSeconds(refreshExpirationMs / 1000))
                .ipAddress(ipAddress)
                .userAgent(truncate(userAgent))
                .build();
        next = sessionsRepository.save(next);

        current.setRevokedAt(LocalDateTime.now());
        current.setRevokedReason(REASON_ROTATED);
        current.setReplacedBy(next.getId());
        current.setLastUsedAt(LocalDateTime.now());
        sessionsRepository.save(current);

        return new RotationResult(current.getUserId(), next.getId(), raw);
    }

    public record RotationResult(UUID userId, UUID sessionId, String rawRefreshToken) {}

    /** Revoke by raw token (logout). Silently ignores unknown tokens. Returns the userId if known. */
    @Transactional
    public UUID revokeByRawToken(String rawRefreshToken, String reason) {
        return sessionsRepository.findByRefreshTokenHash(sha256(rawRefreshToken))
                .map(s -> {
                    if (s.getRevokedAt() == null) {
                        s.setRevokedAt(LocalDateTime.now());
                        s.setRevokedReason(reason);
                        sessionsRepository.save(s);
                    }
                    return s.getUserId();
                })
                .orElse(null);
    }

    /** Revoke one session by id — only if it belongs to the given user. */
    @Transactional
    public void revokeSession(UUID sessionId, UUID userId) {
        auth_sessions session = sessionsRepository.findById(sessionId)
                .orElseThrow(() -> new RuntimeException("Session not found"));
        if (!session.getUserId().equals(userId)) {
            throw new RuntimeException("Session does not belong to the current user");
        }
        if (session.getRevokedAt() == null) {
            session.setRevokedAt(LocalDateTime.now());
            session.setRevokedReason(REASON_USER_REVOKED);
            sessionsRepository.save(session);
        }
    }

    /** Revoke every active session for a user except (optionally) one to keep. Returns count revoked. */
    @Transactional
    public int revokeAllForUser(UUID userId, UUID keepSessionId, String reason) {
        return sessionsRepository.revokeAllForUser(userId, keepSessionId, reason, LocalDateTime.now());
    }

    @Transactional(readOnly = true)
    public List<auth_sessions> listActiveSessions(UUID userId) {
        return sessionsRepository.findByUserIdAndRevokedAtIsNullAndExpiresAtAfterOrderByIssuedAtDesc(
                userId, LocalDateTime.now());
    }

    private static String generateRawToken() {
        byte[] bytes = new byte[32];
        RNG.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static String truncate(String userAgent) {
        if (userAgent == null) return null;
        return userAgent.length() > 512 ? userAgent.substring(0, 512) : userAgent;
    }

    private int resolveMaxActiveSessions() {
        return Math.max(1, maxActiveSessionsConfigured);
    }
}
