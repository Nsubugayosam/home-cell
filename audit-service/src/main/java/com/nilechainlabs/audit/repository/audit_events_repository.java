package com.nilechainlabs.audit.repository;

import com.nilechainlabs.audit.model.audit_events;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface audit_events_repository extends JpaRepository<audit_events, UUID> {

    boolean existsByEventId(String eventId);

    @Query("""
            SELECT a FROM audit_events a
            WHERE (:eventType IS NULL OR a.eventType = :eventType)
              AND (:producer IS NULL OR a.producer = :producer)
              AND (:aggregateId IS NULL OR a.aggregateId = :aggregateId)
              AND (:correlationId IS NULL OR a.correlationId = :correlationId)
            """)
    Page<audit_events> search(
            @Param("eventType") String eventType,
            @Param("producer") String producer,
            @Param("aggregateId") String aggregateId,
            @Param("correlationId") String correlationId,
            Pageable pageable);
}
