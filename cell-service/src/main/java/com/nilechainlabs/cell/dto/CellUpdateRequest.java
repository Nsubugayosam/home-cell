package com.nilechainlabs.cell.dto;

import jakarta.validation.constraints.Positive;
import lombok.*;

/** PATCH body — name/description/capacity only. Status is never settable through this endpoint;
 *  it only ever changes via the dedicated activate/deactivate operations. */
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CellUpdateRequest {
    private String name;
    private String description;

    @Positive
    private Integer capacity;
}
