package com.nilechainlabs.membership.repository;

import com.nilechainlabs.membership.model.memberships;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface memberships_repository extends JpaRepository<memberships, UUID> {

    Optional<memberships> findByUserIdAndStatus(UUID userId, String status);

    boolean existsByUserIdAndStatus(UUID userId, String status);

    long countByCellIdAndStatus(UUID cellId, String status);

    @Query("""
            SELECT m FROM memberships m
            WHERE (:userId IS NULL OR m.userId = :userId)
              AND (:cellId IS NULL OR m.cellId = :cellId)
              AND (:status IS NULL OR m.status = :status)
            """)
    Page<memberships> search(
            @Param("userId") UUID userId,
            @Param("cellId") UUID cellId,
            @Param("status") String status,
            Pageable pageable);
}
