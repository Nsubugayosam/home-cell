package com.nilechainlabs.cell.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.UUID;

/** A cell may have multiple recurring meeting slots (e.g. a weekly meeting plus a monthly event). */
@Entity
@Table(name = "cell_schedules", schema = "cell_schema")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class cell_schedules {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID cellId;

    @Column(nullable = false)
    private String dayOfWeek;

    @Column(nullable = false)
    private LocalTime startTime;

    @Column(nullable = false)
    private LocalTime endTime;

    @Builder.Default
    @Column(nullable = false)
    private String frequency = "WEEKLY";

    @Builder.Default
    @Column(nullable = false)
    private String timezone = "UTC";

    @CreationTimestamp
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;
}
