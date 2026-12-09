package com.nilechainlabs.notification.controller;

import com.nilechainlabs.notification.dto.NotificationResponse;
import com.nilechainlabs.notification.security.RequestContext;
import com.nilechainlabs.notification.service.NotificationService;
import com.nilechainlabs.notification.service.SseEmitterRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;
    private final SseEmitterRegistry sseEmitterRegistry;

    @GetMapping
    @PreAuthorize("hasAuthority('NOTIFICATION:VIEW_OWN')")
    public ResponseEntity<Map<String, Object>> listOwn(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(notificationService.listOwn(status, page, size));
    }

    @PostMapping("/{id}/read")
    @PreAuthorize("hasAuthority('NOTIFICATION:VIEW_OWN')")
    public ResponseEntity<NotificationResponse> markRead(@PathVariable UUID id) {
        return ResponseEntity.ok(notificationService.markRead(id));
    }

    @PostMapping("/read-all")
    @PreAuthorize("hasAuthority('NOTIFICATION:VIEW_OWN')")
    public ResponseEntity<Map<String, Object>> markAllRead() {
        return ResponseEntity.ok(notificationService.markAllRead());
    }

    @GetMapping(value = "/sse/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("hasAuthority('NOTIFICATION:VIEW_OWN')")
    public SseEmitter stream() {
        return sseEmitterRegistry.register(RequestContext.getRequiredUserId());
    }
}
