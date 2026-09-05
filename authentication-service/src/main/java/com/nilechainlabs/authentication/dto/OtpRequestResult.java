package com.nilechainlabs.authentication.dto;
import lombok.*;
import java.time.LocalDateTime;
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class OtpRequestResult {
    private String sessionId;
    private String message;
}