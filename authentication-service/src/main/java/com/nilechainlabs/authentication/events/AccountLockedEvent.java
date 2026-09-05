package com.nilechainlabs.authentication.events;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Getter @Builder @NoArgsConstructor @AllArgsConstructor
public class AccountLockedEvent {
    private UUID userId;
    private String email;
    private long failedAttempts;
    private Instant lockedUntil;
    private String ipAddress;
    private Instant lockedAt;
}
