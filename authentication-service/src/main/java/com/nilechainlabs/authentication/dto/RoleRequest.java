package com.nilechainlabs.authentication.dto;

import lombok.*;
import java.util.List;
import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class RoleRequest {
    private String roleName;
    private String description;
    private String status;
    private UUID createdBy;
    private UUID updatedBy;
    private List<UUID> permissionIds;
}
