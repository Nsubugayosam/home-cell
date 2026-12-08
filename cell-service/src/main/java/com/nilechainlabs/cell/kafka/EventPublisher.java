package com.nilechainlabs.cell.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Minimal publish abstraction wrapping every outbound message in the standard event envelope
 * (Document 6: {@code eventId}, {@code eventType}, {@code eventVersion}, {@code occurredAt},
 * {@code producer}, {@code correlationId}, {@code aggregateId}, {@code payload}) and tagging the
 * Kafka record with an {@code eventType} header. Copied verbatim from authentication-service —
 * fire-and-forget publish, no transactional outbox (see the implementation plan's judgment call
 * on this — matches the platform-wide pattern, not a Cell-Service-specific gap).
 */
@Slf4j
@Component
public class EventPublisher {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    @Value("${spring.application.name}")
    private String producerName;

    public EventPublisher(KafkaTemplate<String, String> kafkaTemplate, ObjectMapper objectMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    public void publish(String topic, String key, Object payload) {
        publish(topic, key, MDC.get("correlationId"), payload);
    }

    public void publish(String topic, String key, String correlationId, Object payload) {
        String eventType = payload.getClass().getSimpleName();
        try {
            Map<String, Object> envelope = new LinkedHashMap<>();
            envelope.put("eventId", UUID.randomUUID().toString());
            envelope.put("eventType", eventType);
            envelope.put("eventVersion", "1.0");
            envelope.put("occurredAt", Instant.now().toString());
            envelope.put("producer", producerName);
            envelope.put("correlationId", correlationId);
            envelope.put("aggregateId", key);
            envelope.put("payload", payload);

            String json = objectMapper.writeValueAsString(envelope);
            ProducerRecord<String, String> record = new ProducerRecord<>(topic, key, json);
            record.headers().add(KafkaHeaderConstants.EVENT_TYPE, eventType.getBytes(StandardCharsets.UTF_8));

            kafkaTemplate.send(record).whenComplete((result, ex) -> {
                if (ex != null) {
                    log.error("Failed to publish {} to topic {}: {}", eventType, topic, ex.getMessage(), ex);
                }
            });
        } catch (Exception e) {
            log.error("Failed to serialize {} for topic {}: {}", eventType, topic, e.getMessage(), e);
        }
    }
}
