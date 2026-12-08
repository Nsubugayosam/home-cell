package com.nilechainlabs.cell.dto;

import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CellResponse {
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
}
