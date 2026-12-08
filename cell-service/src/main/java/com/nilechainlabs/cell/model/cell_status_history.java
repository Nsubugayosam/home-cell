package com.nilechainlabs.cell.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;
import java.util.UUID;

/** One row per activate/deactivate transition — the SRS's cell-change auditability requirement. */
@Entity
@Table(name = "cell_status_history", schema = "cell_schema")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class cell_status_history {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID cellId;

    private String oldStatus;

    @Column(nullable = false)
    private String newStatus;

    private UUID changedBy;

    @CreationTimestamp
    private LocalDateTime changedAt;

    @Column(length = 500)
    private String reason;
}
