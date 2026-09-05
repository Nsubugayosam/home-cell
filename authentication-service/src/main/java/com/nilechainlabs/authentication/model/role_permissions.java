package com.nilechainlabs.authentication.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;
import java.util.UUID;

/** TSK-082: {@code createdBy} (grant actor) is populated automatically by Spring Data JPA Auditing
 *  (shared-core AuditingAutoConfiguration) — journey J02-019 needs a provable audit trail of who
 *  granted a permission to a role, not just when (assignedAt already covered the timestamp half). */
@Entity
@EntityListeners(AuditingEntityListener.class)
@Table(name = "role_permissions", schema = "identity_schema")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class role_permissions {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID roleId;

    @Column(nullable = false)
    private UUID permissionId;

    @CreatedBy
    private UUID createdBy;

    @CreationTimestamp
    private LocalDateTime assignedAt;
}
