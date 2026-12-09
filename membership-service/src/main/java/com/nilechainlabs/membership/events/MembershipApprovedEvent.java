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
public class MembershipApprovedEvent {
    private UUID membershipId;
    private UUID requestId;
    private UUID userId;
    private UUID cellId;
    private String status;
    private UUID reviewedBy;
    private Instant occurredAt;
}
