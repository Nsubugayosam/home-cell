package com.nilechainlabs.authentication.service;

import com.nilechainlabs.authentication.dao.role_permissions_dao;
import com.nilechainlabs.authentication.model.role_permissions;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RolePermissionService {
    private final role_permissions_dao rolePermissionsDao;

    @Transactional
    public role_permissions create(role_permissions entity) {
        return rolePermissionsDao.save(entity);
    }

    public Optional<role_permissions> findById(UUID id) {
        return rolePermissionsDao.findById(id);
    }

    public List<role_permissions> findAll() {
        return rolePermissionsDao.findAll();
    }

    public List<role_permissions> findByRoleId(UUID roleId) {
        return rolePermissionsDao.findByRoleId(roleId);
    }

    public List<role_permissions> findByPermissionId(UUID permissionId) {
        return rolePermissionsDao.findAll().stream()
                .filter(rp -> rp.getPermissionId().equals(permissionId))
                .collect(Collectors.toList());
    }

    @Transactional
    public void deleteById(UUID id) {
        rolePermissionsDao.deleteById(id);
    }
}
