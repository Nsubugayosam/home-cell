package com.nilechainlabs.matching.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class CellMatchResponse {
    private UUID cellId;
    private String cellName;
    private String locationType;
    private BigDecimal latitude;
    private BigDecimal longitude;
    private long distanceMeters;
    private double distanceKm;
    private int availableSpots;
    private int capacity;
    private String meetingDay;
    private LocalTime meetingStartTime;
    private LocalTime meetingEndTime;
    private double overallScore;
}
