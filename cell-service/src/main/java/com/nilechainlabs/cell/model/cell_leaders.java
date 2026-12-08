package com.nilechainlabs.cell.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/** Assigns a user (logical reference into identity_schema.users — no cross-schema FK, same
 *  isolation rule as every other cross-service reference in this platform) as a cell's leader. */
@Entity
@Table(name = "cell_leaders", schema = "cell_schema")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class cell_leaders {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID cellId;

    @Column(nullable = false)
    private UUID userId;

    @Builder.Default
    @Column(nullable = false)
    private String roleType = "LEADER";

    @Column(nullable = false)
    private LocalDate startDate;

    private LocalDate endDate;

    @Builder.Default
    @Column(nullable = false)
    private String status = "ACTIVE";

    @CreationTimestamp
    private LocalDateTime createdAt;

    public boolean isActive() {
        return "ACTIVE".equals(status);
    }
}
