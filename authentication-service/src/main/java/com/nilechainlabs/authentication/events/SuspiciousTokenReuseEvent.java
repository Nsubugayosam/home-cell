package com.nilechainlabs.authentication.events;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/** Canonical token-theft signature: a rotated/revoked refresh token was presented again. */
@Getter @Builder @NoArgsConstructor @AllArgsConstructor
public class SuspiciousTokenReuseEvent {
    private UUID userId;
    private int sessionsRevoked;
    private String ipAddress;
    private String userAgent;
    private Instant detectedAt;
}
