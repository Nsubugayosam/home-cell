package com.nilechainlabs.cell.repository;

import com.nilechainlabs.cell.model.cell_status_history;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface cell_status_history_repository extends JpaRepository<cell_status_history, UUID> {
    List<cell_status_history> findByCellIdOrderByChangedAtDesc(UUID cellId);
}
