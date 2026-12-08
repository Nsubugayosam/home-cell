package com.nilechainlabs.cell.dto;

import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalTime;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CellScheduleRequest {
    @NotNull
    private String dayOfWeek;

    @NotNull
    private LocalTime startTime;

    @NotNull
    private LocalTime endTime;

    /** Defaults to WEEKLY when omitted. */
    private String frequency;

    /** Defaults to UTC when omitted. */
    private String timezone;
}
