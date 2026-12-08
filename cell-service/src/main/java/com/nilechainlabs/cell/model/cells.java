package com.nilechainlabs.cell.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "cells", schema = "cell_schema")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class cells {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String name;

    @Column(length = 1000)
    private String description;

    @Builder.Default
    @Column(nullable = false)
    private String status = "DRAFT";

    @Column(nullable = false)
    private Integer capacity;

    @Builder.Default
    @Column(nullable = false)
    private Boolean acceptingMembers = true;

    private UUID createdBy;

    @CreationTimestamp
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    // Optimistic lock — status transitions (activate/deactivate) and field updates can race under
    // concurrent admin edits; Cell Service has no other conflict-detection mechanism.
    @Version
    @Builder.Default
    private Long version = 0L;
}
