package com.nilechainlabs.cell.dto;

import lombok.*;

import java.time.LocalDate;
import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CellLeaderResponse {
    private UUID id;
    private UUID userId;
    private String roleType;
    private LocalDate startDate;
    private LocalDate endDate;
    private String status;
}
