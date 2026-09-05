package com.nilechainlabs.authentication.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "user_roles", schema = "identity_schema")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class user_roles {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID userId;

    @Column(nullable = false)
    private UUID roleId;

    @CreationTimestamp
    private LocalDateTime assignedAt;
}
