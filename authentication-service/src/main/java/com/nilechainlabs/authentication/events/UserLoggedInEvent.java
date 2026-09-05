package com.nilechainlabs.authentication.events;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Getter @Builder @NoArgsConstructor @AllArgsConstructor
public class UserLoggedInEvent {
    private UUID userId;
    private String username;
    private String email;
    private String ipAddress;
    private String userAgent;
    private UUID authSessionId;
    private Instant loggedInAt;
}
