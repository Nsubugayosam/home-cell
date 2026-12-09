package com.nilechainlabs.matching.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "matching_configuration", schema = "matching_schema")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class matching_configuration {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "config_version", nullable = false, length = 20)
    private String configVersion;

    @Column(name = "initial_radius_km", nullable = false)
    private double initialRadiusKm;

    @Column(name = "expansion_radius_km", nullable = false)
    private double expansionRadiusKm;

    @Column(name = "max_radius_km", nullable = false)
    private double maxRadiusKm;

    @Column(name = "top_n", nullable = false)
    private int topN;

    @Column(name = "distance_weight", nullable = false)
    private double distanceWeight;

    @Column(name = "day_weight", nullable = false)
    private double dayWeight;

    @Column(name = "time_weight", nullable = false)
    private double timeWeight;

    @Column(name = "capacity_weight", nullable = false)
    private double capacityWeight;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
