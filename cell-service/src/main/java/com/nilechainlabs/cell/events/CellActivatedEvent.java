package com.nilechainlabs.cell.events;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Getter @Builder @NoArgsConstructor @AllArgsConstructor
public class CellActivatedEvent {
    private UUID cellId;
    private UUID activatedBy;
    private Instant occurredAt;
}
