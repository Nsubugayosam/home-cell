package com.nilechainlabs.membership.repository;

import com.nilechainlabs.membership.model.cell_transfer_requests;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface cell_transfer_requests_repository extends JpaRepository<cell_transfer_requests, UUID> {
}
