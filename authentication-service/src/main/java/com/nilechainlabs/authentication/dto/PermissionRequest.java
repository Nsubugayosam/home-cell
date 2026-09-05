//permission request dto
package com.nilechainlabs.authentication.dto;
import lombok.*;
import java.util.List;  
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class PermissionRequest {
    private String resource;
    private String action;
    private String description;
    
}
