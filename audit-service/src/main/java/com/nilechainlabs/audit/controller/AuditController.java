package com.nilechainlabs.audit.controller;

import com.nilechainlabs.audit.dto.AuditEventResponse;
import com.nilechainlabs.audit.service.AuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/audit")
@RequiredArgsConstructor
public class AuditController {

    private final AuditService auditService;

    @GetMapping("/events")
    @PreAuthorize("hasAuthority('AUDIT:VIEW')")
    public ResponseEntity<Map<String, Object>> search(
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) String producer,
            @RequestParam(required = false) String aggregateId,
            @RequestParam(required = false) String correlationId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(auditService.search(eventType, producer, aggregateId, correlationId, page, size));
    }

    @GetMapping("/events/{id}")
    @PreAuthorize("hasAuthority('AUDIT:VIEW')")
    public ResponseEntity<AuditEventResponse> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(auditService.getById(id));
    }
}
