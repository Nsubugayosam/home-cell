package com.nilechainlabs.authentication.dto;

import lombok.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class UserResponse {
    private UUID id;
    private String username;
    private String email;
    private String firstName;
    private String lastName;
    private String otherName;
    private String phoneNumber;
    private String status;
    private Boolean forcePasswordChange;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private UUID createdBy;
    private UUID updatedBy;
    private List<RoleInfo> roles;

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class RoleInfo {
        private UUID roleId;
        private String roleName;
    }
}
