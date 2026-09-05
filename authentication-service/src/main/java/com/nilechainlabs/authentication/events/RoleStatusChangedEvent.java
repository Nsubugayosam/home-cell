package com.nilechainlabs.authentication.events;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Getter @Builder @NoArgsConstructor @AllArgsConstructor
public class RoleStatusChangedEvent {
    private UUID roleId;
    private String roleName;
    private String previousStatus;
    private String newStatus;
    private String reason;
    private String changedBy;
    private Instant changedAt;
}
