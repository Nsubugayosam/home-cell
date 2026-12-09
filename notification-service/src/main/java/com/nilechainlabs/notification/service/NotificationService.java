package com.nilechainlabs.notification.service;

import com.nilechainlabs.notification.dto.NotificationResponse;
import com.nilechainlabs.notification.model.notification_deliveries;
import com.nilechainlabs.notification.model.notifications;
import com.nilechainlabs.notification.repository.notification_deliveries_repository;
import com.nilechainlabs.notification.repository.notification_templates_repository;
import com.nilechainlabs.notification.repository.notifications_repository;
import com.nilechainlabs.notification.security.RequestContext;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final notifications_repository notificationsRepository;
    private final notification_deliveries_repository deliveriesRepository;
    private final notification_templates_repository templatesRepository;
    private final SseEmitterRegistry sseEmitterRegistry;

    public Map<String, Object> listOwn(String status, int page, int size) {
        UUID userId = RequestContext.getRequiredUserId();
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "createdAt"));

        Page<notifications> result = (status != null && !status.isBlank())
                ? notificationsRepository.findByUserIdAndStatus(userId, status.trim().toUpperCase(), pageable)
                : notificationsRepository.findByUserId(userId, pageable);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("content", result.getContent().stream().map(this::toResponse).collect(Collectors.toList()));
        response.put("unreadCount", notificationsRepository.countByUserIdAndStatus(userId, "UNREAD"));
        response.put("page", result.getNumber());
        response.put("size", result.getSize());
        response.put("totalElements", result.getTotalElements());
        response.put("totalPages", result.getTotalPages());
        return response;
    }

    @Transactional
    public NotificationResponse markRead(UUID id) {
        UUID userId = RequestContext.getRequiredUserId();
        notifications n = notificationsRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification not found"));
        if (!userId.equals(n.getUserId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Cannot modify another user's notification");
        }
        if (!"READ".equals(n.getStatus())) {
            n.setStatus("READ");
            n.setReadAt(Instant.now());
            notificationsRepository.save(n);
        }
        return toResponse(n);
    }

    @Transactional
    public Map<String, Object> markAllRead() {
        UUID userId = RequestContext.getRequiredUserId();
        int updated = notificationsRepository.markAllRead(userId, Instant.now());
        return Map.of("updated", updated);
    }

    @Transactional
    public NotificationResponse createAndDispatch(
            UUID userId, String eventType, String defaultTitle, String defaultMessage, UUID referenceId) {
        var template = templatesRepository.findByTemplateKeyAndActiveTrue(eventType).orElse(null);
        String title = template != null ? template.getSubjectTemplate() : defaultTitle;
        String body = template != null ? template.getBodyTemplate() : defaultMessage;
        String channel = template != null ? template.getChannel() : "IN_APP";

        notifications saved = notificationsRepository.save(notifications.builder()
                .userId(userId)
                .title(title)
                .message(body)
                .channel(channel)
                .eventType(eventType)
                .referenceId(referenceId)
                .status("UNREAD")
                .build());

        deliveriesRepository.save(notification_deliveries.builder()
                .notificationId(saved.getId())
                .channel(channel)
                .status("SENT")
                .attemptCount(1)
                .deliveredAt(Instant.now())
                .build());

        NotificationResponse response = toResponse(saved);
        sseEmitterRegistry.push(userId, response);
        return response;
    }

    private NotificationResponse toResponse(notifications n) {
        return NotificationResponse.builder()
                .id(n.getId())
                .userId(n.getUserId())
                .title(n.getTitle())
                .message(n.getMessage())
                .channel(n.getChannel())
                .eventType(n.getEventType())
                .referenceId(n.getReferenceId())
                .status(n.getStatus())
                .readAt(n.getReadAt())
                .createdAt(n.getCreatedAt())
                .build();
    }
}
