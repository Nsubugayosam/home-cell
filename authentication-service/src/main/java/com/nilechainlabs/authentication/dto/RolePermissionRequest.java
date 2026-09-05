package com.nilechainlabs.authentication.dto;

import lombok.*;
import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class RolePermissionRequest {
    private UUID roleId;
    private UUID permissionId;
}
