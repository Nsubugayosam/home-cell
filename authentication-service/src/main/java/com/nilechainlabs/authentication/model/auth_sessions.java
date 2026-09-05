package com.nilechainlabs.authentication.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * One row per issued refresh token. A "session" from the user's point of view
 * (a logged-in device). Rotation: each refresh revokes this row and creates a
 * replacement, linked via {@code replacedBy} so token reuse is detectable.
 */
@Entity
@Table(name = "auth_sessions", schema = "identity_schema")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class auth_sessions {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID userId;

    /** SHA-256 hex of the opaque refresh token. The raw token is never stored. */
    @Column(nullable = false, unique = true, length = 64)
    private String refreshTokenHash;

    @CreationTimestamp
    private LocalDateTime issuedAt;

    @Column(nullable = false)
    private LocalDateTime expiresAt;

    private LocalDateTime lastUsedAt;

    private LocalDateTime revokedAt;

    private String revokedReason;

    /** Session id that superseded this one on rotation. */
    private UUID replacedBy;

    private String ipAddress;

    @Column(length = 512)
    private String userAgent;

    public boolean isActive() {
        return revokedAt == null && expiresAt.isAfter(LocalDateTime.now());
    }
}
