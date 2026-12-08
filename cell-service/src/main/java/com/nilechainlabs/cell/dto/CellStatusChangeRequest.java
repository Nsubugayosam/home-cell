package com.nilechainlabs.cell.dto;

import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CellStatusChangeRequest {
    private String reason;
}
