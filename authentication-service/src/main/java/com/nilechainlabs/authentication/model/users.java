package com.nilechainlabs.authentication.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "users", schema = "identity_schema")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class users{
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true)
    private String username;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String passwordHash;

    private String firstName;

    private String lastName;

    private String otherName;

    private String phoneNumber;

    @Builder.Default
    @Column(nullable = false)
    private String status = "ACTIVE";

    private LocalDateTime lockedUntil;

    private LocalDateTime passwordChangedAt;

    private LocalDateTime passwordExpiresAt;

    @Builder.Default
    private Boolean forcePasswordChange = true;

    @CreationTimestamp
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    private UUID createdBy;

    private UUID updatedBy;
}
