package com.nilechainlabs.cell.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CellCreateRequest {
    @NotBlank
    private String name;

    private String description;

    @NotNull
    @Positive
    private Integer capacity;

    /** Optional — a cell can be created without a location and have one set later via
     *  {@code PUT /api/v1/cells/{id}/location}. */
    @Valid
    private CellLocationRequest location;

    /** Optional initial meeting slot — a cell can be created without one and have schedule
     *  entries added later via the schedule sub-resource. */
    @Valid
    private CellScheduleRequest schedule;
}
