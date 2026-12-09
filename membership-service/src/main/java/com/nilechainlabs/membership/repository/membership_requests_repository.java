package com.nilechainlabs.membership.repository;

import com.nilechainlabs.membership.model.membership_requests;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface membership_requests_repository extends JpaRepository<membership_requests, UUID> {

    boolean existsByUserIdAndCellIdAndStatus(UUID userId, UUID cellId, String status);

    List<membership_requests> findByCellIdAndStatus(UUID cellId, String status);

    @Query("""
            SELECT r FROM membership_requests r
            WHERE (:userId IS NULL OR r.userId = :userId)
              AND (:cellId IS NULL OR r.cellId = :cellId)
              AND (:status IS NULL OR r.status = :status)
            """)
    Page<membership_requests> search(
            @Param("userId") UUID userId,
            @Param("cellId") UUID cellId,
            @Param("status") String status,
            Pageable pageable);
}
