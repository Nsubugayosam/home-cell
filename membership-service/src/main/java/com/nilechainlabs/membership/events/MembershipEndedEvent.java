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
public class MembershipEndedEvent {
    private UUID membershipId;
    private UUID userId;
    private UUID cellId;
    private String reason;
    private UUID endedBy;
    private Instant occurredAt;
}
