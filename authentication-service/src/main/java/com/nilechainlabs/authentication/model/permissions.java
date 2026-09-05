package com.nilechainlabs.authentication.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "permissions", schema = "identity_schema")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class permissions {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String resource;

    @Column(nullable = false)
    private String action;

    private String description;

    @CreationTimestamp
    private LocalDateTime createdAt;
}
