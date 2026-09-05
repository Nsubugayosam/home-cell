package com.nilechainlabs.authentication.repository;

import com.nilechainlabs.authentication.model.auth_sessions;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface auth_sessions_repository extends JpaRepository<auth_sessions, UUID> {

    Optional<auth_sessions> findByRefreshTokenHash(String refreshTokenHash);

    List<auth_sessions> findByUserIdAndRevokedAtIsNullAndExpiresAtAfterOrderByIssuedAtDesc(
            UUID userId, LocalDateTime now);

    @Modifying
    @Query("UPDATE auth_sessions s SET s.revokedAt = :now, s.revokedReason = :reason "
            + "WHERE s.userId = :userId AND s.revokedAt IS NULL AND (:keep IS NULL OR s.id <> :keep)")
    int revokeAllForUser(@Param("userId") UUID userId,
                         @Param("keep") UUID keepSessionId,
                         @Param("reason") String reason,
                         @Param("now") LocalDateTime now);
}
