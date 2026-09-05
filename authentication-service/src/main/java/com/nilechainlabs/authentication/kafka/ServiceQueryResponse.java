package com.nilechainlabs.authentication.kafka;

import java.util.Map;

/**
 * Reply to a {@link ServiceQueryEvent}, published to the request's {@code replyTopic}.
 *
 * <p><b>Correlation contract:</b> the authoritative id for matching a reply to the request that
 * triggered it is the envelope's top-level {@code correlationId} field — the same envelope
 * {@link EventPublisher} wraps every message in ({@code eventId}, {@code eventType},
 * {@code eventVersion}, {@code occurredAt}, {@code producer}, {@code correlationId},
 * {@code aggregateId}, {@code payload}). {@link AbstractServiceQueryConsumer} sets that field
 * explicitly from {@link ServiceQueryEvent#getCorrelationId()} (via
 * {@link EventPublisher#publish(String, String, String, Object)}) rather than leaving it to
 * fall back to request-tracing MDC state, which is not populated on a Kafka listener thread.
 * A consumer reading a reply should use {@code envelope.correlationId} — never a field inside
 * {@code payload} — to match it back to the request it sent.
 *
 * <p>This type is public and stands alone (not nested in {@link AbstractServiceQueryConsumer}) so
 * a future service consuming replies has something concrete to code its deserialization against.
 * {@code queryType} is echoed back from the request for convenience when one reply topic serves
 * more than one concurrent query type; {@code result} is exactly what the responder's
 * {@code handleQuery(...)} returned ({@code null} means "not found"/unrecognized).
 */
public record ServiceQueryResponse(String queryType, Map<String, Object> result) {
}
