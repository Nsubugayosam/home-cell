package com.nilechainlabs.authentication.dto;

import lombok.*;
import java.util.List;
import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class LoginResponse {
    private String accessToken;
    private UUID userId;
    private String username;
    private String email;
    private List<String> authorities;
}
