package com.nilechainlabs.cell.dto;

import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CellStatusHistoryResponse {
    private UUID id;
    private String oldStatus;
    private String newStatus;
    private UUID changedBy;
    private LocalDateTime changedAt;
    private String reason;
}
