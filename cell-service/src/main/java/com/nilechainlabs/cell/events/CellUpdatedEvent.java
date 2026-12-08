package com.nilechainlabs.cell.events;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Getter @Builder @NoArgsConstructor @AllArgsConstructor
public class CellUpdatedEvent {
    private UUID cellId;
    private String name;
    private String description;
    private UUID updatedBy;
    private Instant occurredAt;
}
