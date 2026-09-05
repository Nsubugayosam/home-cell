package com.nilechainlabs.authentication.repository;

import com.nilechainlabs.authentication.model.login_history;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface login_history_repository extends JpaRepository<login_history, UUID> {

    Page<login_history> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    /** TSK-176: unpaged variant for export — the on-screen view stays capped at 100/page. */
    List<login_history> findByUserIdOrderByCreatedAtDesc(UUID userId);

    long countByEmailAndEventTypeAndCreatedAtAfter(String email, String eventType, LocalDateTime after);
}
