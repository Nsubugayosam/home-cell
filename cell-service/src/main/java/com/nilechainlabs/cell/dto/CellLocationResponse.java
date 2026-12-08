package com.nilechainlabs.cell.dto;

import lombok.*;

import java.math.BigDecimal;

/** {@code approximate} is true whenever the caller wasn't authorized to see the exact coordinates
 *  and {@link #latitude}/{@link #longitude} were rounded (~1km) instead of returned as stored. */
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CellLocationResponse {
    private BigDecimal latitude;
    private BigDecimal longitude;
    private String locationType;
    private Integer accuracyMeters;
    private boolean approximate;
}
