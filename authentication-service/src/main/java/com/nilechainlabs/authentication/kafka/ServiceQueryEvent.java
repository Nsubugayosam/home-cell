package com.nilechainlabs.authentication.kafka;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.Map;

/**
 * A synchronous-style request-response query sent over Kafka — the mechanism Home Cell's
 * architecture requires other services to use to ask "who is this user" instead of a direct
 * service-to-service REST call. Published to {@link KafkaTopicConstants#AUTHENTICATION_EVENTS}
 * tagged with the {@link KafkaHeaderConstants#EVENT_TYPE} header {@code "ServiceQueryEvent"}.
 *
 * <p>{@code correlationId} must be unique per outstanding request (the caller generates it, e.g. a
 * random UUID) — it comes back as the reply's envelope-level {@code correlationId} (see
 * {@link ServiceQueryResponse}), which is what the caller matches against to resolve the right
 * in-flight request when listening on a shared {@link #replyTopic}. {@code replyTopic} should be a
 * topic the caller itself consumes; nothing here polls for a response.
 */
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ServiceQueryEvent {
    private String queryType;
    private Map<String, Object> criteria;
    private String correlationId;
    private String replyTopic;
}
