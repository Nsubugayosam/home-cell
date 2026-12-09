package com.nilechainlabs.audit.service;

import com.nilechainlabs.audit.dto.AuditEventResponse;
import com.nilechainlabs.audit.model.audit_events;
import com.nilechainlabs.audit.repository.audit_events_repository;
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
public class AuditService {

    private final audit_events_repository auditEventsRepository;

    @Transactional
    public void record(
            String eventId,
            String eventType,
            String topic,
            String producer,
            String aggregateId,
            String actorId,
            String correlationId,
            Instant occurredAt,
            String payloadJson) {
        if (auditEventsRepository.existsByEventId(eventId)) {
            return;
        }
        auditEventsRepository.save(audit_events.builder()
                .eventId(eventId)
                .eventType(eventType)
                .topic(topic)
                .producer(producer)
                .aggregateId(aggregateId)
                .actorId(actorId)
                .correlationId(correlationId)
                .occurredAt(occurredAt)
                .payloadJson(payloadJson)
                .build());
    }

    public Map<String, Object> search(
            String eventType, String producer, String aggregateId, String correlationId, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 200),
                Sort.by(Sort.Direction.DESC, "recordedAt"));
        Page<audit_events> result = auditEventsRepository.search(
                blankToNull(eventType),
                blankToNull(producer),
                blankToNull(aggregateId),
                blankToNull(correlationId),
                pageable);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("content", result.getContent().stream().map(this::toResponse).collect(Collectors.toList()));
        response.put("page", result.getNumber());
        response.put("size", result.getSize());
        response.put("totalElements", result.getTotalElements());
        response.put("totalPages", result.getTotalPages());
        return response;
    }

    public AuditEventResponse getById(UUID id) {
        audit_events e = auditEventsRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Audit event not found"));
        return toResponse(e);
    }

    private String blankToNull(String val) {
        return (val == null || val.isBlank()) ? null : val.trim();
    }

    private AuditEventResponse toResponse(audit_events e) {
        return AuditEventResponse.builder()
                .id(e.getId())
                .eventId(e.getEventId())
                .eventType(e.getEventType())
                .topic(e.getTopic())
                .producer(e.getProducer())
                .aggregateId(e.getAggregateId())
                .actorId(e.getActorId())
                .correlationId(e.getCorrelationId())
                .occurredAt(e.getOccurredAt())
                .payloadJson(e.getPayloadJson())
                .recordedAt(e.getRecordedAt())
                .build();
    }
}
