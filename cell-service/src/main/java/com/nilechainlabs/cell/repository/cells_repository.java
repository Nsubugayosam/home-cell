package com.nilechainlabs.cell.repository;

import com.nilechainlabs.cell.model.cells;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface cells_repository extends JpaRepository<cells, UUID> {

    // CAST(:query AS string) forces a varchar bind — see users_repository's identical comment in
    // authentication-service for why a plain :query 500s on an unfiltered search.
    @Query("SELECT c FROM cells c WHERE " +
           "(:query IS NULL OR LOWER(c.name) LIKE LOWER(CONCAT('%', CAST(:query AS string), '%'))) " +
           "AND (:status IS NULL OR c.status = :status)")
    Page<cells> search(@Param("query") String query, @Param("status") String status, Pageable pageable);
}
