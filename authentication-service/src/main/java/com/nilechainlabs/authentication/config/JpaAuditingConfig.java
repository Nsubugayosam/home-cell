package com.nilechainlabs.authentication.config;

import com.nilechainlabs.authentication.security.RequestContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

import java.util.Optional;
import java.util.UUID;

/**
 * Enables Spring Data JPA auditing ({@code @CreatedBy} on {@code role_permissions.createdBy} —
 * see its javadoc) with a local {@link AuditorAware} resolving the current actor off the
 * authenticated request's JWT via {@link RequestContext}, falling back to a well-known "system"
 * sentinel when auditing fires outside an authenticated request (seed/bootstrap code).
 */
@Configuration
@EnableJpaAuditing(auditorAwareRef = "auditorProvider")
public class JpaAuditingConfig {

    /** Well-known "no authenticated actor" sentinel — the nil UUID. */
    public static final UUID SYSTEM_ACTOR_ID = new UUID(0L, 0L);

    @Bean
    public AuditorAware<UUID> auditorProvider() {
        return () -> Optional.ofNullable(RequestContext.getUserId()).or(() -> Optional.of(SYSTEM_ACTOR_ID));
    }
}
