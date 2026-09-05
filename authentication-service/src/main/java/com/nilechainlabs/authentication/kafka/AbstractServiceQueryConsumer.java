package com.nilechainlabs.authentication.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;

import java.util.Map;

/**
 * Base for a Kafka-based query-responder: a concrete subclass supplies an {@code @KafkaListener}
 * that dispatches inbound records here by header (see {@code ServiceQueryConsumer}), and this
 * class handles the common envelope-parsing / response-publishing plumbing.
 */
@Slf4j
public abstract class AbstractServiceQueryConsumer {

    private final ObjectMapper objectMapper;
    private final EventPublisher eventPublisher;

    protected AbstractServiceQueryConsumer(ObjectMapper objectMapper, EventPublisher eventPublisher) {
        this.objectMapper = objectMapper;
        this.eventPublisher = eventPublisher;
    }

    /** Answers one query; return {@code null} for "not found"/unrecognized criteria. */
    protected abstract Map<String, Object> handleQuery(ServiceQueryEvent query);

    protected void consumeQuery(ConsumerRecord<String, String> record) {
        ServiceQueryEvent query;
        try {
            query = objectMapper.readValue(record.value(), ServiceQueryEvent.class);
        } catch (Exception e) {
            log.error("Failed to parse ServiceQueryEvent from topic {}: {}", record.topic(), e.getMessage(), e);
            return;
        }

        Map<String, Object> result;
        try {
            result = handleQuery(query);
        } catch (Exception e) {
            log.error("Query handler failed for queryType={}: {}", query.getQueryType(), e.getMessage(), e);
            result = null;
        }

        if (query.getReplyTopic() != null && !query.getReplyTopic().isBlank()) {
            // Explicit correlationId, not the MDC-based publish(topic, key, payload) overload —
            // this runs on a Kafka listener thread, where MDC carries no meaningful value. See
            // ServiceQueryResponse's javadoc for the resulting correlation contract.
            eventPublisher.publish(query.getReplyTopic(), query.getCorrelationId(),
                    query.getCorrelationId(), new ServiceQueryResponse(query.getQueryType(), result));
        }
    }
}
