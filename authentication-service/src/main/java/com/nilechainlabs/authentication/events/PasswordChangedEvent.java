package com.nilechainlabs.authentication.events;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Getter @Builder @NoArgsConstructor @AllArgsConstructor
public class PasswordChangedEvent {
    public static final String TYPE_CHANGE = "CHANGE";
    public static final String TYPE_RESET = "RESET";

    private UUID userId;
    private String email;
    private String changeType;
    private int sessionsRevoked;
    private String ipAddress;
    private Instant changedAt;
}
