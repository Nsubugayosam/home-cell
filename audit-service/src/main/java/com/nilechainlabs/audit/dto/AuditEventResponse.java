package com.nilechainlabs.audit.dto;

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
public class AuditEventResponse {
    private UUID id;
    private String eventId;
    private String eventType;
    private String topic;
    private String producer;
    private String aggregateId;
    private String actorId;
    private String correlationId;
    private Instant occurredAt;
    private String payloadJson;
    private Instant recordedAt;
}
