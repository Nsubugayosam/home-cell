package com.nilechainlabs.authentication.dto;

import lombok.*;

import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class UserRequest {
    private String username;
    private String email;
    private String password;
    private String firstName;
    private String lastName;
    private String otherName;
    private String phoneNumber;
    private String status;
    private Boolean forcePasswordChange;
    private UUID createdBy;
    private UUID updatedBy;
    private String roleName;
}
