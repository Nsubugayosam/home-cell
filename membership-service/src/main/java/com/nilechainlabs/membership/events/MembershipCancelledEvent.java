package com.nilechainlabs.membership.events;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MembershipCancelledEvent {
    private UUID requestId;
    private UUID userId;
    private UUID cellId;
    private String reason;
    private Instant occurredAt;
}
