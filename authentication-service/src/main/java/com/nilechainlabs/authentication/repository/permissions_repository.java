package com.nilechainlabs.authentication.repository;

import com.nilechainlabs.authentication.model.permissions;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface permissions_repository extends JpaRepository<permissions, UUID> {
    java.util.List<permissions> findAllByOrderByCreatedAtDesc();
    Optional<permissions> findByResourceAndAction(String resource, String action);
}
