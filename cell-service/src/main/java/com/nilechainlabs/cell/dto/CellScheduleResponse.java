package com.nilechainlabs.cell.dto;

import lombok.*;

import java.time.LocalTime;
import java.util.UUID;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CellScheduleResponse {
    private UUID id;
    private String dayOfWeek;
    private LocalTime startTime;
    private LocalTime endTime;
    private String frequency;
    private String timezone;
}
