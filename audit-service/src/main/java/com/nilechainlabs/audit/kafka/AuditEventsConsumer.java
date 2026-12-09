package com.nilechainlabs.audit.kafka;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nilechainlabs.audit.service.AuditService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class AuditEventsConsumer {

    private final ObjectMapper objectMapper;
    private final AuditService auditService;

    @KafkaListener(
            topics = {
                    KafkaTopicConstants.IDENTITY_EVENTS,
                    KafkaTopicConstants.CELL_EVENTS,
                    KafkaTopicConstants.MEMBERSHIP_EVENTS,
                    KafkaTopicConstants.NOTIFICATION_EVENTS,
                    KafkaTopicConstants.AUDIT_EVENTS
            },
            groupId = "audit-service-group")
    public void onDomainEvent(
            String message,
            @Header(KafkaHeaders.RECEIVED_TOPIC) String topic) {
        try {
            JsonNode root = objectMapper.readTree(message);
            String eventId = root.path("eventId").asText(UUID.randomUUID().toString());
            String eventType = root.path("eventType").asText("UnknownEvent");
            String producer = root.path("producer").asText(null);
            String aggregateId = root.path("aggregateId").asText(null);
            String correlationId = root.path("correlationId").asText(null);

            Instant occurredAt = null;
            if (root.hasNonNull("occurredAt")) {
                try {
                    occurredAt = Instant.parse(root.path("occurredAt").asText());
                } catch (Exception ignored) {
                }
            }

            JsonNode payload = root.path("payload");
            String actorId = firstNonNullText(payload, "reviewedBy", "transferredBy", "endedBy", "createdBy", "userId");
            String payloadJson = payload.isMissingNode() ? message : objectMapper.writeValueAsString(payload);

            auditService.record(eventId, eventType, topic, producer, aggregateId, actorId, correlationId, occurredAt, payloadJson);
        } catch (Exception e) {
            log.error("Failed to record audit event from topic {}: {}", topic, e.getMessage(), e);
        }
    }

    private String firstNonNullText(JsonNode node, String... fields) {
        for (String field : fields) {
            if (node.hasNonNull(field)) {
                return node.path(field).asText();
            }
        }
        return null;
    }
}
