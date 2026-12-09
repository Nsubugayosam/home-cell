package com.nilechainlabs.matching.repository;

import com.nilechainlabs.matching.model.matching_configuration;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface matching_configuration_repository extends JpaRepository<matching_configuration, UUID> {

    Optional<matching_configuration> findFirstByActiveTrueOrderByUpdatedAtDesc();
}
