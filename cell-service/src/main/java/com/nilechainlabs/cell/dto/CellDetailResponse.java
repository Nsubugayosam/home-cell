package com.nilechainlabs.cell.dto;

import lombok.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** {@code GET /api/v1/cells/{id}} response — the flat {@link CellResponse} fields plus the
 *  cell's location (privacy-filtered, null if none set) and schedule entries embedded, so a
 *  client doesn't need three round trips to render a cell detail page. Leaders are not embedded
 *  here — that sub-resource has its own listing endpoint and its own permission gate
 *  ({@code CELL:MANAGE_MEMBERS}), stricter than the {@code CELL:VIEW} this endpoint requires. */
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CellDetailResponse {
    private UUID id;
    private String name;
    private String description;
    private String status;
    private Integer capacity;
    private Boolean acceptingMembers;
    private UUID createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private Long version;
    private CellLocationResponse location;
    private List<CellScheduleResponse> schedules;
}
