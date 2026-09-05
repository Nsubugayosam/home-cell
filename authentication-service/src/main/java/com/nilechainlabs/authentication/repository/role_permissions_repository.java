package com.nilechainlabs.authentication.repository;

import com.nilechainlabs.authentication.model.role_permissions;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface role_permissions_repository extends JpaRepository<role_permissions, UUID> {
    List<role_permissions> findAllByOrderByAssignedAtDesc();
    List<role_permissions> findByRoleId(UUID roleId);
    List<role_permissions> findByPermissionId(UUID permissionId);
    void deleteByRoleId(UUID roleId);
}
