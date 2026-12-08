package com.nilechainlabs.cell.dto;

import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;
import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CellLeaderRequest {
    /** Logical reference to identity_schema.users(id) — this service never validates the id
     *  exists there (no cross-schema query, no synchronous cross-service call). */
    @NotNull
    private UUID userId;

    /** Defaults to LEADER when omitted. */
    private String roleType;

    @NotNull
    private LocalDate startDate;
}
