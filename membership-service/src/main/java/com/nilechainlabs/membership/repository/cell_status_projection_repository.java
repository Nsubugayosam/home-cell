package com.nilechainlabs.membership.repository;

import com.nilechainlabs.membership.model.cell_status_projection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface cell_status_projection_repository extends JpaRepository<cell_status_projection, UUID> {
}
