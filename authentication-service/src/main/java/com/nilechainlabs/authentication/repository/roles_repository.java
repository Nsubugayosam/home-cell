package com.nilechainlabs.authentication.repository;

import com.nilechainlabs.authentication.model.roles;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface roles_repository extends JpaRepository<roles, UUID> {
    java.util.List<roles> findAllByOrderByCreatedAtDesc();
    Optional<roles> findByRoleName(String roleName);
}
