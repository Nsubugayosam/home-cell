package com.nilechainlabs.cell.events;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/** Matching Service's projection re-derives available capacity from this — Cell Service itself
 *  never computes live occupancy (that lives in Matching's projection, fed by Membership's
 *  events; see Document 11 §39). */
@Getter @Builder @NoArgsConstructor @AllArgsConstructor
public class CellCapacityChangedEvent {
    private UUID cellId;
    private Integer previousCapacity;
    private Integer newCapacity;
    private Instant occurredAt;
}
