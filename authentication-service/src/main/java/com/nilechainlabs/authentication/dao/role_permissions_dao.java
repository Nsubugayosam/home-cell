package com.nilechainlabs.authentication.dao;

import com.nilechainlabs.authentication.model.role_permissions;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface role_permissions_dao {
    Optional<role_permissions> findById(UUID id);
    List<role_permissions> findAll();
    List<role_permissions> findByRoleId(UUID roleId);
    role_permissions save(role_permissions entity);
    void deleteById(UUID id);
    void deleteByRoleId(UUID roleId);
}
