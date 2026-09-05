package com.nilechainlabs.authentication.dto;
import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ResendOtp {
    private String sessionId;
}
