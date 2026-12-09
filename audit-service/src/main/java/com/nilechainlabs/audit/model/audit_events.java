package com.nilechainlabs.audit.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "audit_events", schema = "audit_schema")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class audit_events {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "event_id", nullable = false, unique = true, length = 100)
    private String eventId;

    @Column(name = "event_type", nullable = false, length = 100)
    private String eventType;

    @Column(nullable = false, length = 100)
    private String topic;

    @Column(length = 100)
    private String producer;

    @Column(name = "aggregate_id", length = 100)
    private String aggregateId;

    @Column(name = "actor_id", length = 100)
    private String actorId;

    @Column(name = "correlation_id", length = 100)
    private String correlationId;

    @Column(name = "occurred_at")
    private Instant occurredAt;

    @Column(name = "payload_json", nullable = false, columnDefinition = "text")
    private String payloadJson;

    @Column(name = "recorded_at", nullable = false, updatable = false)
    private Instant recordedAt;

    @PrePersist
    void onCreate() {
        if (recordedAt == null) {
            recordedAt = Instant.now();
        }
    }
}
