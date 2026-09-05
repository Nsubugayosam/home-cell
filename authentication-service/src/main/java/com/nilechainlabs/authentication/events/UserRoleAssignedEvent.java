package com.nilechainlabs.authentication.events;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Getter @Builder @NoArgsConstructor @AllArgsConstructor
public class UserRoleAssignedEvent {
    private UUID userId;
    private String username;
    private UUID roleId;
    private String roleName;
    private String assignedBy;
    private Instant assignedAt;
}
