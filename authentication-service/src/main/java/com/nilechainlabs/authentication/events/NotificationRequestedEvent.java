package com.nilechainlabs.authentication.events;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/** Published to {@code church.notification.events} for the (future) Notification Service to
 *  dispatch — this service never sends email/SMS itself. */
@Getter @Builder @NoArgsConstructor @AllArgsConstructor
public class NotificationRequestedEvent {
    private String notificationType;
    private List<RecipientInfo> recipients;
    private Map<String, String> templateVariables;
    private List<String> channels;
    private String priority;
}
