package com.nilechainlabs.authentication.repository;

import com.nilechainlabs.authentication.model.user_roles;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface user_roles_repository extends JpaRepository<user_roles, UUID> {
    List<user_roles> findAllByOrderByAssignedAtDesc();
    List<user_roles> findByUserId(UUID userId);
    List<user_roles> findByRoleId(UUID roleId);
    void deleteByUserId(UUID userId);
}
