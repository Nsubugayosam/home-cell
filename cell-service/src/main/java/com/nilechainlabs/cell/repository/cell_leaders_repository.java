package com.nilechainlabs.cell.repository;

import com.nilechainlabs.cell.model.cell_leaders;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface cell_leaders_repository extends JpaRepository<cell_leaders, UUID> {
    List<cell_leaders> findByCellId(UUID cellId);
    List<cell_leaders> findByCellIdAndStatus(UUID cellId, String status);
    Optional<cell_leaders> findByIdAndCellId(UUID id, UUID cellId);

    // Backs the CELL_LEADER own-cell-only object-level authorization check (Document 4 §33): is
    // this user an active leader of this specific cell?
    boolean existsByCellIdAndUserIdAndStatus(UUID cellId, UUID userId, String status);
}
