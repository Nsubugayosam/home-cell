package com.nilechainlabs.membership.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "cell_status_projection", schema = "membership_schema")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class cell_status_projection {

    @Id
    @Column(name = "cell_id")
    private UUID cellId;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "accepting_members", nullable = false)
    @Builder.Default
    private boolean acceptingMembers = true;

    private Integer capacity;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
