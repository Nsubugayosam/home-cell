package com.nilechainlabs.matching.kafka;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nilechainlabs.matching.model.cell_search_projection;
import com.nilechainlabs.matching.repository.cell_search_projection_repository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

/**
 * Maintains {@code matching_schema.cell_search_projection} from {@code church.cell.events} and
 * {@code church.membership.events} (Document 2 §39: no direct queries to cell_schema or
 * membership_schema).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ProjectionEventsConsumer {

    private final ObjectMapper objectMapper;
    private final cell_search_projection_repository projectionRepository;

    @KafkaListener(topics = KafkaTopicConstants.CELL_EVENTS, groupId = "matching-service-group")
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

            cell_search_projection proj = projectionRepository.findById(cellId)
                    .orElseGet(() -> cell_search_projection.builder()
                            .cellId(cellId)
                            .cellName("Unknown Cell")
                            .status("DRAFT")
                            .acceptingMembers(true)
                            .capacity(1)
                            .currentMemberCount(0)
                            .build());

            switch (eventType) {
                case "CellCreatedEvent" -> {
                    proj.setCellName(payload.path("name").asText(proj.getCellName()));
                    proj.setStatus(payload.path("status").asText("DRAFT"));
                    if (payload.hasNonNull("capacity")) {
                        proj.setCapacity(payload.path("capacity").asInt());
                    }
                }
                case "CellUpdatedEvent" -> {
                    if (payload.hasNonNull("name")) {
                        proj.setCellName(payload.path("name").asText());
                    }
                    if (payload.hasNonNull("capacity")) {
                        proj.setCapacity(payload.path("capacity").asInt());
                    }
                    if (payload.hasNonNull("acceptingMembers")) {
                        proj.setAcceptingMembers(payload.path("acceptingMembers").asBoolean());
                    }
                }
                case "CellActivatedEvent" -> proj.setStatus("ACTIVE");
                case "CellDeactivatedEvent" -> {
                    proj.setStatus(payload.path("newStatus").asText("INACTIVE"));
                    proj.setAcceptingMembers(false);
                }
                case "CellCapacityChangedEvent" -> {
                    if (payload.hasNonNull("newCapacity")) {
                        proj.setCapacity(payload.path("newCapacity").asInt());
                    }
                }
                case "CellLocationChangedEvent" -> {
                    if (payload.hasNonNull("latitude")) {
                        proj.setLatitude(new BigDecimal(payload.path("latitude").asText()));
                    }
                    if (payload.hasNonNull("longitude")) {
                        proj.setLongitude(new BigDecimal(payload.path("longitude").asText()));
                    }
                    if (payload.hasNonNull("locationType")) {
                        proj.setLocationType(payload.path("locationType").asText());
                    }
                }
                case "CellScheduleChangedEvent" -> {
                    String action = payload.path("action").asText("");
                    if ("DELETED".equalsIgnoreCase(action)) {
                        proj.setMeetingDay(null);
                        proj.setMeetingStartTime(null);
                        proj.setMeetingEndTime(null);
                    } else {
                        if (payload.hasNonNull("dayOfWeek")) {
                            proj.setMeetingDay(payload.path("dayOfWeek").asText());
                        }
                        if (payload.hasNonNull("startTime")) {
                            proj.setMeetingStartTime(LocalTime.parse(payload.path("startTime").asText()));
                        }
                        if (payload.hasNonNull("endTime")) {
                            proj.setMeetingEndTime(LocalTime.parse(payload.path("endTime").asText()));
                        }
                    }
                }
                default -> {
                    log.debug("Ignoring cell event type {}", eventType);
                    return;
                }
            }

            proj.setUpdatedAt(now);
            projectionRepository.save(proj);
        } catch (Exception e) {
            log.error("Failed to process cell event in matching-service: {}", e.getMessage(), e);
        }
    }

    @KafkaListener(topics = KafkaTopicConstants.MEMBERSHIP_EVENTS, groupId = "matching-service-group")
    @Transactional
    public void onMembershipEvent(String message) {
        try {
            JsonNode root = objectMapper.readTree(message);
            String eventType = root.path("eventType").asText("");
            JsonNode payload = root.path("payload");
            Instant now = Instant.now();

            switch (eventType) {
                case "MembershipApprovedEvent" -> {
                    String cellIdRaw = payload.path("cellId").asText(null);
                    if (cellIdRaw != null) {
                        adjustMemberCount(UUID.fromString(cellIdRaw), 1, now);
                    }
                }
                case "MembershipEndedEvent" -> {
                    String cellIdRaw = payload.path("cellId").asText(null);
                    if (cellIdRaw != null) {
                        adjustMemberCount(UUID.fromString(cellIdRaw), -1, now);
                    }
                }
                case "MembershipTransferredEvent" -> {
                    String fromRaw = payload.path("fromCellId").asText(null);
                    String toRaw = payload.path("toCellId").asText(null);
                    if (fromRaw != null) {
                        adjustMemberCount(UUID.fromString(fromRaw), -1, now);
                    }
                    if (toRaw != null) {
                        adjustMemberCount(UUID.fromString(toRaw), 1, now);
                    }
                }
                default -> log.debug("Ignoring membership event type {}", eventType);
            }
        } catch (Exception e) {
            log.error("Failed to process membership event in matching-service: {}", e.getMessage(), e);
        }
    }

    private void adjustMemberCount(UUID cellId, int delta, Instant now) {
        projectionRepository.findById(cellId).ifPresent(proj -> {
            int current = proj.getCurrentMemberCount() != null ? proj.getCurrentMemberCount() : 0;
            proj.setCurrentMemberCount(Math.max(0, current + delta));
            proj.setUpdatedAt(now);
            projectionRepository.save(proj);
        });
    }
}
