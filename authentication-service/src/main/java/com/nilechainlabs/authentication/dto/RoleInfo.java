//role info dto
package com.nilechainlabs.authentication.dto;
import lombok.*;
import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class RoleInfo {
    private UUID roleId;
    private String roleName;
}
