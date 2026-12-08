package com.nilechainlabs.cell.events;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Payload-minimized per Document 6's data-minimization rule: carries only what Matching
 *  Service's projection needs to build its own search index ({@code latitude}/{@code longitude}/
 *  {@code locationType} — Matching applies its own privacy-aware rounding on display, same as
 *  this service's own {@code GET} responses do), not every column on {@code cell_locations}
 *  (e.g. {@code accuracyMeters} is omitted — no consumer needs it). */
@Getter @Builder @NoArgsConstructor @AllArgsConstructor
public class CellLocationChangedEvent {
    private UUID cellId;
    private BigDecimal latitude;
    private BigDecimal longitude;
    private String locationType;
    private Instant occurredAt;
}
