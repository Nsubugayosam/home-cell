package com.nilechainlabs.authentication.dto;

import lombok.*;
import java.time.LocalDateTime;
import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class PermissionResponse {
    private UUID id;
    private String resource;
    private String action;
    private String description;
    private LocalDateTime createdAt;
}
