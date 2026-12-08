package com.nilechainlabs.cell.service;

import com.nilechainlabs.cell.dto.*;
import com.nilechainlabs.cell.events.*;
import com.nilechainlabs.cell.exception.ConflictException;
import com.nilechainlabs.cell.exception.ForbiddenException;
import com.nilechainlabs.cell.exception.ResourceNotFoundException;
import com.nilechainlabs.cell.kafka.EventPublisher;
import com.nilechainlabs.cell.kafka.KafkaTopicConstants;
import com.nilechainlabs.cell.model.*;
import com.nilechainlabs.cell.repository.*;
import com.nilechainlabs.cell.security.RequestContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Cell aggregate root's business logic: CRUD, lifecycle (activate/deactivate + status history),
 * location (with privacy-aware read filtering), schedule sub-resource, and leader assignment
 * sub-resource. Kept as one service class, matching authentication-service's precedent of one
 * service per aggregate (e.g. {@code UserService} covers users + their role links) rather than
 * splitting by table.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CellService {

    private static final Set<String> UNRESTRICTED_CELL_ROLES = Set.of(
            "SUPER_ADMIN", "ADMIN", "CELL_COORDINATOR");

    private final cells_repository cellsRepository;
    private final cell_locations_repository cellLocationsRepository;
    private final cell_schedules_repository cellSchedulesRepository;
    private final cell_leaders_repository cellLeadersRepository;
    private final cell_status_history_repository cellStatusHistoryRepository;
    private final EventPublisher eventPublisher;

    // ── CRUD ─────────────────────────────────────────────────────────────────

    @Transactional
    public CellDetailResponse create(CellCreateRequest request) {
        UUID actorId = RequestContext.getUserId();

        cells cell = cellsRepository.save(cells.builder()
                .name(request.getName())
                .description(request.getDescription())
                .status("DRAFT")
                .capacity(request.getCapacity())
                .acceptingMembers(true)
                .createdBy(actorId)
                .build());

        cell_locations location = null;
        if (request.getLocation() != null) {
            location = saveLocation(cell.getId(), request.getLocation());
        }

        cell_schedules schedule = null;
        if (request.getSchedule() != null) {
            schedule = saveSchedule(cell.getId(), request.getSchedule());
        }

        eventPublisher.publish(KafkaTopicConstants.CELL_EVENTS, cell.getId().toString(),
                CellCreatedEvent.builder()
                        .cellId(cell.getId())
                        .name(cell.getName())
                        .status(cell.getStatus())
                        .capacity(cell.getCapacity())
                        .createdBy(actorId)
                        .occurredAt(Instant.now())
                        .build());

        if (location != null) {
            publishLocationChanged(location);
        }
        if (schedule != null) {
            publishScheduleChanged(schedule, "ADDED");
        }

        return toDetailResponse(cell, location, schedule != null ? List.of(schedule) : List.of());
    }

    public CellDetailResponse getById(UUID id) {
        cells cell = findCellOrThrow(id);
        cell_locations location = cellLocationsRepository.findByCellId(id).orElse(null);
        List<cell_schedules> schedules = cellSchedulesRepository.findByCellId(id);
        return toDetailResponse(cell, location, schedules);
    }

    public Map<String, Object> list(String query, String status, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 200),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        String normalizedQuery = (query == null || query.isBlank()) ? null : query.trim();
        String normalizedStatus = (status == null || status.isBlank()) ? null : status.trim();
        Page<cells> result = cellsRepository.search(normalizedQuery, normalizedStatus, pageable);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("content", result.getContent().stream().map(this::toResponse).collect(Collectors.toList()));
        response.put("page", result.getNumber());
        response.put("size", result.getSize());
        response.put("totalElements", result.getTotalElements());
        response.put("totalPages", result.getTotalPages());
        return response;
    }

    @Transactional
    public CellResponse update(UUID id, CellUpdateRequest request) {
        cells cell = findCellOrThrow(id);
        assertCanManageCell(cell.getId());

        if (request.getName() != null) {
            cell.setName(request.getName());
        }
        if (request.getDescription() != null) {
            cell.setDescription(request.getDescription());
        }
        Integer previousCapacity = cell.getCapacity();
        if (request.getCapacity() != null) {
            cell.setCapacity(request.getCapacity());
        }
        cells saved = cellsRepository.save(cell);

        eventPublisher.publish(KafkaTopicConstants.CELL_EVENTS, saved.getId().toString(),
                CellUpdatedEvent.builder()
                        .cellId(saved.getId())
                        .name(saved.getName())
                        .description(saved.getDescription())
                        .updatedBy(RequestContext.getUserId())
                        .occurredAt(Instant.now())
                        .build());

        if (request.getCapacity() != null && !request.getCapacity().equals(previousCapacity)) {
            eventPublisher.publish(KafkaTopicConstants.CELL_EVENTS, saved.getId().toString(),
                    CellCapacityChangedEvent.builder()
                            .cellId(saved.getId())
                            .previousCapacity(previousCapacity)
                            .newCapacity(saved.getCapacity())
                            .occurredAt(Instant.now())
                            .build());
        }

        return toResponse(saved);
    }

    @Transactional
    public void delete(UUID id) {
        cells cell = findCellOrThrow(id);
        assertCanManageCell(cell.getId());
        cellsRepository.delete(cell);
    }

    // ── Lifecycle ────────────────────────────────────────────────────────────

    @Transactional
    public CellResponse activate(UUID id, CellStatusChangeRequest request) {
        cells cell = findCellOrThrow(id);
        assertCanManageCell(cell.getId());

        if ("ACTIVE".equals(cell.getStatus())) {
            throw new ConflictException("Cell is already ACTIVE");
        }
        if ("ARCHIVED".equals(cell.getStatus())) {
            throw new ConflictException("An ARCHIVED cell cannot be activated");
        }

        String previousStatus = cell.getStatus();
        cell.setStatus("ACTIVE");
        cells saved = cellsRepository.save(cell);
        recordStatusChange(saved.getId(), previousStatus, "ACTIVE",
                request != null ? request.getReason() : null);

        eventPublisher.publish(KafkaTopicConstants.CELL_EVENTS, saved.getId().toString(),
                CellActivatedEvent.builder()
                        .cellId(saved.getId())
                        .activatedBy(RequestContext.getUserId())
                        .occurredAt(Instant.now())
                        .build());

        return toResponse(saved);
    }

    @Transactional
    public CellResponse deactivate(UUID id, CellStatusChangeRequest request) {
        cells cell = findCellOrThrow(id);
        assertCanManageCell(cell.getId());

        if (!"ACTIVE".equals(cell.getStatus())) {
            throw new ConflictException("Only an ACTIVE cell can be deactivated");
        }

        String previousStatus = cell.getStatus();
        cell.setStatus("INACTIVE");
        cells saved = cellsRepository.save(cell);
        String reason = request != null ? request.getReason() : null;
        recordStatusChange(saved.getId(), previousStatus, "INACTIVE", reason);

        eventPublisher.publish(KafkaTopicConstants.CELL_EVENTS, saved.getId().toString(),
                CellDeactivatedEvent.builder()
                        .cellId(saved.getId())
                        .deactivatedBy(RequestContext.getUserId())
                        .reason(reason)
                        .occurredAt(Instant.now())
                        .build());

        return toResponse(saved);
    }

    public List<CellStatusHistoryResponse> getStatusHistory(UUID id) {
        findCellOrThrow(id);
        return cellStatusHistoryRepository.findByCellIdOrderByChangedAtDesc(id).stream()
                .map(this::toStatusHistoryResponse)
                .collect(Collectors.toList());
    }

    private void recordStatusChange(UUID cellId, String oldStatus, String newStatus, String reason) {
        cellStatusHistoryRepository.save(cell_status_history.builder()
                .cellId(cellId)
                .oldStatus(oldStatus)
                .newStatus(newStatus)
                .changedBy(RequestContext.getUserId())
                .reason(reason)
                .build());
    }

    // ── Location ─────────────────────────────────────────────────────────────

    @Transactional
    public CellLocationResponse setLocation(UUID id, CellLocationRequest request) {
        cells cell = findCellOrThrow(id);
        assertCanManageCell(cell.getId());
        cell_locations saved = saveLocation(id, request);
        publishLocationChanged(saved);
        return toLocationResponse(saved, true);
    }

    public CellLocationResponse getLocation(UUID id) {
        findCellOrThrow(id);
        cell_locations location = cellLocationsRepository.findByCellId(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cell has no location set: " + id));
        return toLocationResponse(location, canSeeExactLocation(id));
    }

    private cell_locations saveLocation(UUID cellId, CellLocationRequest request) {
        cell_locations location = cellLocationsRepository.findByCellId(cellId).orElse(null);
        if (location == null) {
            location = cell_locations.builder().cellId(cellId).build();
        }
        location.setLatitude(request.getLatitude());
        location.setLongitude(request.getLongitude());
        location.setLocationType(request.getLocationType());
        location.setAccuracyMeters(request.getAccuracyMeters());
        return cellLocationsRepository.save(location);
    }

    private void publishLocationChanged(cell_locations location) {
        eventPublisher.publish(KafkaTopicConstants.CELL_EVENTS, location.getCellId().toString(),
                CellLocationChangedEvent.builder()
                        .cellId(location.getCellId())
                        .latitude(location.getLatitude())
                        .longitude(location.getLongitude())
                        .locationType(location.getLocationType())
                        .occurredAt(Instant.now())
                        .build());
    }

    /** PUBLIC locations, and callers with {@code CELL:MANAGE_MEMBERS} or leading this specific
     *  cell, see exact coordinates; everyone else gets ~1km-rounded coordinates. Implements the
     *  plan's judgment call #4 — the repeated cross-document requirement that a private cell
     *  host's exact address never leaks by default. */
    private boolean canSeeExactLocation(UUID cellId) {
        if (RequestContext.hasAuthority("CELL:MANAGE_MEMBERS")) {
            return true;
        }
        UUID userId = RequestContext.getUserId();
        return userId != null
                && cellLeadersRepository.existsByCellIdAndUserIdAndStatus(cellId, userId, "ACTIVE");
    }

    private CellLocationResponse toLocationResponse(cell_locations location, boolean callerAuthorized) {
        boolean showExact = callerAuthorized || "PUBLIC".equals(location.getLocationType());
        return CellLocationResponse.builder()
                .latitude(showExact ? location.getLatitude() : roundToApproximate(location.getLatitude()))
                .longitude(showExact ? location.getLongitude() : roundToApproximate(location.getLongitude()))
                .locationType(location.getLocationType())
                .accuracyMeters(location.getAccuracyMeters())
                .approximate(!showExact)
                .build();
    }

    /** Two decimal places of lat/lng is ~1.1km of precision at the equator — matches the
     *  "~1km precision" requirement without needing a geo library for a single rounding step. */
    private BigDecimal roundToApproximate(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    // ── Schedule ─────────────────────────────────────────────────────────────

    public List<CellScheduleResponse> listSchedules(UUID id) {
        findCellOrThrow(id);
        return cellSchedulesRepository.findByCellId(id).stream()
                .map(this::toScheduleResponse)
                .collect(Collectors.toList());
    }

    @Transactional
    public CellScheduleResponse addSchedule(UUID id, CellScheduleRequest request) {
        cells cell = findCellOrThrow(id);
        assertCanManageCell(cell.getId());
        cell_schedules saved = saveSchedule(id, request);
        publishScheduleChanged(saved, "ADDED");
        return toScheduleResponse(saved);
    }

    @Transactional
    public CellScheduleResponse updateSchedule(UUID id, UUID scheduleId, CellScheduleRequest request) {
        cells cell = findCellOrThrow(id);
        assertCanManageCell(cell.getId());
        cell_schedules schedule = cellSchedulesRepository.findById(scheduleId)
                .filter(s -> s.getCellId().equals(id))
                .orElseThrow(() -> new ResourceNotFoundException("Schedule not found for this cell: " + scheduleId));

        applyScheduleRequest(schedule, request);
        cell_schedules saved = cellSchedulesRepository.save(schedule);
        publishScheduleChanged(saved, "UPDATED");
        return toScheduleResponse(saved);
    }

    @Transactional
    public void deleteSchedule(UUID id, UUID scheduleId) {
        cells cell = findCellOrThrow(id);
        assertCanManageCell(cell.getId());
        cell_schedules schedule = cellSchedulesRepository.findById(scheduleId)
                .filter(s -> s.getCellId().equals(id))
                .orElseThrow(() -> new ResourceNotFoundException("Schedule not found for this cell: " + scheduleId));

        cellSchedulesRepository.delete(schedule);
        publishScheduleChanged(schedule, "REMOVED");
    }

    private cell_schedules saveSchedule(UUID cellId, CellScheduleRequest request) {
        if (!request.getStartTime().isBefore(request.getEndTime())) {
            throw new IllegalArgumentException("startTime must be before endTime");
        }
        cell_schedules schedule = cell_schedules.builder().cellId(cellId).build();
        applyScheduleRequest(schedule, request);
        return cellSchedulesRepository.save(schedule);
    }

    private void applyScheduleRequest(cell_schedules schedule, CellScheduleRequest request) {
        if (!request.getStartTime().isBefore(request.getEndTime())) {
            throw new IllegalArgumentException("startTime must be before endTime");
        }
        schedule.setDayOfWeek(request.getDayOfWeek());
        schedule.setStartTime(request.getStartTime());
        schedule.setEndTime(request.getEndTime());
        schedule.setFrequency(request.getFrequency() != null ? request.getFrequency() : "WEEKLY");
        schedule.setTimezone(request.getTimezone() != null ? request.getTimezone() : "UTC");
    }

    private void publishScheduleChanged(cell_schedules schedule, String changeType) {
        eventPublisher.publish(KafkaTopicConstants.CELL_EVENTS, schedule.getCellId().toString(),
                CellScheduleChangedEvent.builder()
                        .cellId(schedule.getCellId())
                        .scheduleId(schedule.getId())
                        .dayOfWeek(schedule.getDayOfWeek())
                        .startTime(schedule.getStartTime())
                        .endTime(schedule.getEndTime())
                        .changeType(changeType)
                        .occurredAt(Instant.now())
                        .build());
    }

    // ── Leaders ──────────────────────────────────────────────────────────────

    public List<CellLeaderResponse> listLeaders(UUID id) {
        findCellOrThrow(id);
        return cellLeadersRepository.findByCellId(id).stream()
                .map(this::toLeaderResponse)
                .collect(Collectors.toList());
    }

    @Transactional
    public CellLeaderResponse addLeader(UUID id, CellLeaderRequest request) {
        cells cell = findCellOrThrow(id);
        assertCanManageCell(cell.getId());

        cell_leaders saved = cellLeadersRepository.save(cell_leaders.builder()
                .cellId(id)
                .userId(request.getUserId())
                .roleType(request.getRoleType() != null ? request.getRoleType() : "LEADER")
                .startDate(request.getStartDate())
                .status("ACTIVE")
                .build());

        return toLeaderResponse(saved);
    }

    @Transactional
    public void removeLeader(UUID id, UUID leaderId) {
        cells cell = findCellOrThrow(id);
        assertCanManageCell(cell.getId());

        cell_leaders leader = cellLeadersRepository.findByIdAndCellId(leaderId, id)
                .orElseThrow(() -> new ResourceNotFoundException("Leader assignment not found for this cell: " + leaderId));

        leader.setStatus("INACTIVE");
        leader.setEndDate(LocalDate.now());
        cellLeadersRepository.save(leader);
    }

    // ── Object-level authorization (Document 4 §33) ─────────────────────────

    /** Callers holding SUPER_ADMIN/ADMIN/CELL_COORDINATOR act platform-wide (coordinator
     *  "assigned area" scoping is deliberately deferred — see the plan's judgment call #6, no
     *  document models the org-hierarchy needed to implement it). Anyone else — in practice a
     *  CELL_LEADER, the only other role holding any cell-mutating permission — must be an active
     *  leader of this specific cell, per Document 4 §33's required test case
     *  (CELL_LEADER → unrelated cell → Deny). */
    private void assertCanManageCell(UUID cellId) {
        List<String> roles = RequestContext.getRoles();
        if (roles.stream().anyMatch(UNRESTRICTED_CELL_ROLES::contains)) {
            return;
        }
        UUID userId = RequestContext.getUserId();
        if (userId == null || !cellLeadersRepository.existsByCellIdAndUserIdAndStatus(cellId, userId, "ACTIVE")) {
            throw new ForbiddenException("You are not an active leader of this cell");
        }
    }

    // ── Mapping ──────────────────────────────────────────────────────────────

    private cells findCellOrThrow(UUID id) {
        return cellsRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cell not found: " + id));
    }

    private CellResponse toResponse(cells cell) {
        return CellResponse.builder()
                .id(cell.getId())
                .name(cell.getName())
                .description(cell.getDescription())
                .status(cell.getStatus())
                .capacity(cell.getCapacity())
                .acceptingMembers(cell.getAcceptingMembers())
                .createdBy(cell.getCreatedBy())
                .createdAt(cell.getCreatedAt())
                .updatedAt(cell.getUpdatedAt())
                .version(cell.getVersion())
                .build();
    }

    private CellDetailResponse toDetailResponse(cells cell, cell_locations location, List<cell_schedules> schedules) {
        return CellDetailResponse.builder()
                .id(cell.getId())
                .name(cell.getName())
                .description(cell.getDescription())
                .status(cell.getStatus())
                .capacity(cell.getCapacity())
                .acceptingMembers(cell.getAcceptingMembers())
                .createdBy(cell.getCreatedBy())
                .createdAt(cell.getCreatedAt())
                .updatedAt(cell.getUpdatedAt())
                .version(cell.getVersion())
                .location(location != null ? toLocationResponse(location, canSeeExactLocation(cell.getId())) : null)
                .schedules(schedules.stream().map(this::toScheduleResponse).collect(Collectors.toList()))
                .build();
    }

    private CellScheduleResponse toScheduleResponse(cell_schedules schedule) {
        return CellScheduleResponse.builder()
                .id(schedule.getId())
                .dayOfWeek(schedule.getDayOfWeek())
                .startTime(schedule.getStartTime())
                .endTime(schedule.getEndTime())
                .frequency(schedule.getFrequency())
                .timezone(schedule.getTimezone())
                .build();
    }

    private CellLeaderResponse toLeaderResponse(cell_leaders leader) {
        return CellLeaderResponse.builder()
                .id(leader.getId())
                .userId(leader.getUserId())
                .roleType(leader.getRoleType())
                .startDate(leader.getStartDate())
                .endDate(leader.getEndDate())
                .status(leader.getStatus())
                .build();
    }

    private CellStatusHistoryResponse toStatusHistoryResponse(cell_status_history history) {
        return CellStatusHistoryResponse.builder()
                .id(history.getId())
                .oldStatus(history.getOldStatus())
                .newStatus(history.getNewStatus())
                .changedBy(history.getChangedBy())
                .changedAt(history.getChangedAt())
                .reason(history.getReason())
                .build();
    }
}
