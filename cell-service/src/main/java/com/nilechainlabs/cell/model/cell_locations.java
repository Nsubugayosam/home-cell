package com.nilechainlabs.cell.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/** One row per cell — a cell has at most one location, set/replaced via {@code PUT .../location}. */
@Entity
@Table(name = "cell_locations", schema = "cell_schema")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class cell_locations {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true)
    private UUID cellId;

    @Column(nullable = false, precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(nullable = false, precision = 9, scale = 6)
    private BigDecimal longitude;

    /** PRIVATE / PUBLIC / APPROXIMATE — governs whether {@link #latitude}/{@link #longitude} are
     *  returned exactly or rounded to ~1km precision to an unauthorized caller. */
    @Builder.Default
    @Column(nullable = false)
    private String locationType = "PRIVATE";

    private Integer accuracyMeters;

    @CreationTimestamp
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;
}
