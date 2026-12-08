package com.nilechainlabs.cell.events;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/** Membership Service consumes this specifically (Doc 7 §67 / Doc 11 §40) to apply its own
 *  local business rules once a cell it references goes inactive. */
@Getter @Builder @NoArgsConstructor @AllArgsConstructor
public class CellDeactivatedEvent {
    private UUID cellId;
    private UUID deactivatedBy;
    private String reason;
    private Instant occurredAt;
}
