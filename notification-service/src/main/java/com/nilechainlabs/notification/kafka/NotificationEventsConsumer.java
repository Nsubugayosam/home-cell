package com.nilechainlabs.notification.kafka;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nilechainlabs.notification.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationEventsConsumer {

    private final ObjectMapper objectMapper;
    private final NotificationService notificationService;

    @KafkaListener(
            topics = {KafkaTopicConstants.NOTIFICATION_EVENTS, KafkaTopicConstants.MEMBERSHIP_EVENTS},
            groupId = "notification-service-group")
    public void onEvent(String message) {
        try {
            JsonNode root = objectMapper.readTree(message);
            String eventType = root.path("eventType").asText("");
            JsonNode payload = root.path("payload");

            UUID userId = parseUuid(payload.path("userId").asText(null));
            if (userId == null) {
                return;
            }
            UUID refId = parseUuid(payload.path("membershipId").asText(
                    payload.path("requestId").asText(null)));

            String defaultTitle = eventType.replaceAll("([A-Z])", " $1").trim();
            String defaultMessage = payload.path("message").asText(
                    payload.path("reason").asText("Notification for event: " + eventType));

            notificationService.createAndDispatch(userId, eventType, defaultTitle, defaultMessage, refId);
        } catch (Exception e) {
            log.error("Failed to process notification event: {}", e.getMessage(), e);
        }
    }

    private UUID parseUuid(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
