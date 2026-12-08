package com.nilechainlabs.cell.repository;

import com.nilechainlabs.cell.model.cell_locations;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface cell_locations_repository extends JpaRepository<cell_locations, UUID> {
    Optional<cell_locations> findByCellId(UUID cellId);
}
