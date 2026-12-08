package com.nilechainlabs.cell.controller;

import com.nilechainlabs.cell.dto.*;
import com.nilechainlabs.cell.service.CellService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Cell Service's full API surface. Not built here: {@code GET /cells/{id}/members} (Membership
 * Service's data once it exists) and any public/anonymous search endpoint (Matching Service's —
 * Doc9 §29 / Doc5 §19 explicitly name it as the owner of the discovery/search surface).
 */
@RestController
@RequestMapping("/api/v1/cells")
@RequiredArgsConstructor
public class CellController {

    private final CellService cellService;

    @GetMapping
    @PreAuthorize("hasAuthority('CELL:VIEW')")
    public ResponseEntity<Map<String, Object>> list(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(cellService.list(query, status, page, size));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('CELL:VIEW')")
    public ResponseEntity<CellDetailResponse> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(cellService.getById(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('CELL:CREATE')")
    public ResponseEntity<CellDetailResponse> create(@Valid @RequestBody CellCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(cellService.create(request));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAuthority('CELL:UPDATE')")
    public ResponseEntity<CellResponse> update(@PathVariable UUID id, @Valid @RequestBody CellUpdateRequest request) {
        return ResponseEntity.ok(cellService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('CELL:DELETE')")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        cellService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAuthority('CELL:ACTIVATE')")
    public ResponseEntity<CellResponse> activate(@PathVariable UUID id,
                                                  @RequestBody(required = false) CellStatusChangeRequest request) {
        return ResponseEntity.ok(cellService.activate(id, request));
    }

    @PostMapping("/{id}/deactivate")
    @PreAuthorize("hasAuthority('CELL:DEACTIVATE')")
    public ResponseEntity<CellResponse> deactivate(@PathVariable UUID id,
                                                     @RequestBody(required = false) CellStatusChangeRequest request) {
        return ResponseEntity.ok(cellService.deactivate(id, request));
    }

    @GetMapping("/{id}/status-history")
    @PreAuthorize("hasAuthority('CELL:VIEW')")
    public ResponseEntity<List<CellStatusHistoryResponse>> statusHistory(@PathVariable UUID id) {
        return ResponseEntity.ok(cellService.getStatusHistory(id));
    }

    // ── Location ─────────────────────────────────────────────────────────────

    @GetMapping("/{id}/location")
    @PreAuthorize("hasAuthority('CELL:VIEW')")
    public ResponseEntity<CellLocationResponse> getLocation(@PathVariable UUID id) {
        return ResponseEntity.ok(cellService.getLocation(id));
    }

    @PutMapping("/{id}/location")
    @PreAuthorize("hasAuthority('CELL:UPDATE')")
    public ResponseEntity<CellLocationResponse> setLocation(@PathVariable UUID id,
                                                              @Valid @RequestBody CellLocationRequest request) {
        return ResponseEntity.ok(cellService.setLocation(id, request));
    }

    // ── Schedule ─────────────────────────────────────────────────────────────

    @GetMapping("/{id}/schedule")
    @PreAuthorize("hasAuthority('CELL:VIEW')")
    public ResponseEntity<List<CellScheduleResponse>> listSchedules(@PathVariable UUID id) {
        return ResponseEntity.ok(cellService.listSchedules(id));
    }

    @PostMapping("/{id}/schedule")
    @PreAuthorize("hasAuthority('CELL:UPDATE')")
    public ResponseEntity<CellScheduleResponse> addSchedule(@PathVariable UUID id,
                                                              @Valid @RequestBody CellScheduleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(cellService.addSchedule(id, request));
    }

    @PatchMapping("/{id}/schedule/{scheduleId}")
    @PreAuthorize("hasAuthority('CELL:UPDATE')")
    public ResponseEntity<CellScheduleResponse> updateSchedule(@PathVariable UUID id, @PathVariable UUID scheduleId,
                                                                 @Valid @RequestBody CellScheduleRequest request) {
        return ResponseEntity.ok(cellService.updateSchedule(id, scheduleId, request));
    }

    @DeleteMapping("/{id}/schedule/{scheduleId}")
    @PreAuthorize("hasAuthority('CELL:UPDATE')")
    public ResponseEntity<Void> deleteSchedule(@PathVariable UUID id, @PathVariable UUID scheduleId) {
        cellService.deleteSchedule(id, scheduleId);
        return ResponseEntity.noContent().build();
    }

    // ── Leaders ──────────────────────────────────────────────────────────────

    @GetMapping("/{id}/leaders")
    @PreAuthorize("hasAuthority('CELL:VIEW')")
    public ResponseEntity<List<CellLeaderResponse>> listLeaders(@PathVariable UUID id) {
        return ResponseEntity.ok(cellService.listLeaders(id));
    }

    @PostMapping("/{id}/leaders")
    @PreAuthorize("hasAuthority('CELL:MANAGE_MEMBERS')")
    public ResponseEntity<CellLeaderResponse> addLeader(@PathVariable UUID id,
                                                          @Valid @RequestBody CellLeaderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(cellService.addLeader(id, request));
    }

    @DeleteMapping("/{id}/leaders/{leaderId}")
    @PreAuthorize("hasAuthority('CELL:MANAGE_MEMBERS')")
    public ResponseEntity<Void> removeLeader(@PathVariable UUID id, @PathVariable UUID leaderId) {
        cellService.removeLeader(id, leaderId);
        return ResponseEntity.noContent().build();
    }
}
