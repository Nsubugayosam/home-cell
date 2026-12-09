package com.nilechainlabs.membership.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "cell_transfer_requests", schema = "membership_schema")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class cell_transfer_requests {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "membership_id", nullable = false)
    private UUID membershipId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "from_cell_id", nullable = false)
    private UUID fromCellId;

    @Column(name = "to_cell_id", nullable = false)
    private UUID toCellId;

    @Column(nullable = false, length = 20)
    @Builder.Default
    private String status = "APPROVED";

    @Column(length = 500)
    private String reason;

    @Column(name = "requested_by")
    private UUID requestedBy;

    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
