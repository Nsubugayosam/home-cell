package com.nilechainlabs.notification.repository;

import com.nilechainlabs.notification.model.notifications;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.UUID;

@Repository
public interface notifications_repository extends JpaRepository<notifications, UUID> {

    Page<notifications> findByUserId(UUID userId, Pageable pageable);

    Page<notifications> findByUserIdAndStatus(UUID userId, String status, Pageable pageable);

    long countByUserIdAndStatus(UUID userId, String status);

    @Modifying
    @Query("UPDATE notifications n SET n.status = 'READ', n.readAt = :readAt WHERE n.userId = :userId AND n.status = 'UNREAD'")
    int markAllRead(@Param("userId") UUID userId, @Param("readAt") Instant readAt);
}
