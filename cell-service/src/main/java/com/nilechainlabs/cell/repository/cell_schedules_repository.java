package com.nilechainlabs.cell.repository;

import com.nilechainlabs.cell.model.cell_schedules;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface cell_schedules_repository extends JpaRepository<cell_schedules, UUID> {
    List<cell_schedules> findByCellId(UUID cellId);
    void deleteByIdAndCellId(UUID id, UUID cellId);
}
