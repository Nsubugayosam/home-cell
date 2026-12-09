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
public class MembershipResponse {
    private UUID id;
    private UUID userId;
    private UUID cellId;
    private String status;
    private Instant joinedAt;
    private Instant endedAt;
    private Instant createdAt;
    private Instant updatedAt;
}
