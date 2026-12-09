package com.nilechainlabs.membership.dto;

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
public class MembershipHistoryResponse {
    private UUID id;
    private UUID membershipId;
    private String oldStatus;
    private String newStatus;
    private UUID changedBy;
    private Instant changedAt;
    private String reason;
}
