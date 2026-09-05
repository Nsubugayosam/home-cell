//verify otp request DTO
package com.nilechainlabs.authentication.dto;
import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class VerifyOtpRequest {
    private String sessionId;
    private String otp;
}
