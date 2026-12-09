package com.nilechainlabs.membership.kafka;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nilechainlabs.membership.events.MembershipCancelledEvent;
import com.nilechainlabs.membership.model.cell_status_projection;
import com.nilechainlabs.membership.model.membership_requests;
import com.nilechainlabs.membership.repository.cell_status_projection_repository;
import com.nilechainlabs.membership.repository.membership_requests_repository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Consumes {@code church.cell.events} to maintain a local {@code cell_status_projection}
 * (no cross-schema DB queries) and cancels pending membership requests when a cell is deactivated
 * (Doc 7 §67, Doc 11 §40).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CellEventsConsumer {

    private final ObjectMapper objectMapper;
    private final cell_status_projection_repository cellStatusProjectionRepository;
    private final membership_requests_repository membershipRequestsRepository;
    private final EventPublisher eventPublisher;

    @KafkaListener(topics = KafkaTopicConstants.CELL_EVENTS, groupId = "membership-service-group")
    @Transactional
    public void onCellEvent(String message) {
        try {
            JsonNode root = objectMapper.readTree(message);
            String eventType = root.path("eventType").asText("");
            JsonNode payload = root.path("payload");
            String cellIdRaw = payload.path("cellId").asText(null);
            if (cellIdRaw == null) {
                return;
            }
            UUID cellId = UUID.fromString(cellIdRaw);
            Instant now = Instant.now();

            switch (eventType) {
                case "CellCreatedEvent" -> {
                    cell_status_projection proj = cellStatusProjectionRepository.findById(cellId)
                            .orElseGet(() -> cell_status_projection.builder().cellId(cellId).build());
                    proj.setStatus(payload.path("status").asText("DRAFT"));
                    proj.setAcceptingMembers(true);
                    if (payload.hasNonNull("capacity")) {
                        proj.setCapacity(payload.path("capacity").asInt());
                    }
                    proj.setUpdatedAt(now);
                    cellStatusProjectionRepository.save(proj);
                }
                case "CellUpdatedEvent" -> {
                    cell_status_projection proj = cellStatusProjectionRepository.findById(cellId)
                            .orElseGet(() -> cell_status_projection.builder().cellId(cellId).status("ACTIVE").build());
                    if (payload.hasNonNull("acceptingMembers")) {
                        proj.setAcceptingMembers(payload.path("acceptingMembers").asBoolean());
                    }
                    if (payload.hasNonNull("capacity")) {
                        proj.setCapacity(payload.path("capacity").asInt());
                    }
                    proj.setUpdatedAt(now);
                    cellStatusProjectionRepository.save(proj);
                }
                case "CellActivatedEvent" -> {
                    cell_status_projection proj = cellStatusProjectionRepository.findById(cellId)
                            .orElseGet(() -> cell_status_projection.builder().cellId(cellId).acceptingMembers(true).build());
                    proj.setStatus("ACTIVE");
                    proj.setUpdatedAt(now);
                    cellStatusProjectionRepository.save(proj);
                }
                case "CellCapacityChangedEvent" -> {
                    cell_status_projection proj = cellStatusProjectionRepository.findById(cellId)
                            .orElseGet(() -> cell_status_projection.builder().cellId(cellId).status("ACTIVE").acceptingMembers(true).build());
                    if (payload.hasNonNull("newCapacity")) {
                        proj.setCapacity(payload.path("newCapacity").asInt());
                    }
                    proj.setUpdatedAt(now);
                    cellStatusProjectionRepository.save(proj);
                }
                case "CellDeactivatedEvent" -> {
                    String newStatus = payload.path("newStatus").asText("INACTIVE");
                    cell_status_projection proj = cellStatusProjectionRepository.findById(cellId)
                            .orElseGet(() -> cell_status_projection.builder().cellId(cellId).build());
                    proj.setStatus(newStatus);
                    proj.setAcceptingMembers(false);
                    proj.setUpdatedAt(now);
                    cellStatusProjectionRepository.save(proj);

                    List<membership_requests> pending = membershipRequestsRepository.findByCellIdAndStatus(cellId, "PENDING");
                    for (membership_requests req : pending) {
                        req.setStatus("CANCELLED");
                        req.setReason("Cell deactivated");
                        req.setReviewedAt(now);
                        membershipRequestsRepository.save(req);

                        eventPublisher.publish(KafkaTopicConstants.MEMBERSHIP_EVENTS, req.getId().toString(),
                                MembershipCancelledEvent.builder()
                                        .requestId(req.getId())
                                        .userId(req.getUserId())
                                        .cellId(req.getCellId())
                                        .reason("Cell deactivated")
                                        .occurredAt(now)
                                        .build());
                    }
                }
                default -> log.debug("Ignoring cell event type {}", eventType);
            }
        } catch (Exception e) {
            log.error("Failed to process cell event: {}", e.getMessage(), e);
        }
    }
}
