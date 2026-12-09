package com.nilechainlabs.matching.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalTime;

@Data
public class MatchingSearchRequest {

    @NotNull(message = "latitude is required")
    @DecimalMin(value = "-90.0", message = "latitude must be >= -90")
    @DecimalMax(value = "90.0", message = "latitude must be <= 90")
    private Double latitude;

    @NotNull(message = "longitude is required")
    @DecimalMin(value = "-180.0", message = "longitude must be >= -180")
    @DecimalMax(value = "180.0", message = "longitude must be <= 180")
    private Double longitude;

    @DecimalMin(value = "0.5", message = "radiusKm must be >= 0.5")
    @DecimalMax(value = "100.0", message = "radiusKm must be <= 100")
    private Double radiusKm;

    private String preferredDay;

    private LocalTime preferredTime;

    @Min(1)
    @Max(20)
    private Integer limit;
}
