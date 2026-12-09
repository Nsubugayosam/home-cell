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
public class MembershipTransferredEvent {
    private UUID transferId;
    private UUID oldMembershipId;
    private UUID newMembershipId;
    private UUID userId;
    private UUID fromCellId;
    private UUID toCellId;
    private String reason;
    private UUID transferredBy;
    private Instant occurredAt;
}
