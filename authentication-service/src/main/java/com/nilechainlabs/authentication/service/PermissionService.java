package com.nilechainlabs.authentication.service;

import com.nilechainlabs.authentication.dao.permissions_dao;
import com.nilechainlabs.authentication.model.permissions;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PermissionService {
    private final permissions_dao permissionsDao;

    @Transactional
    public permissions create(permissions entity) {
        return permissionsDao.save(entity);
    }

    public Optional<permissions> findById(UUID id) {
        return permissionsDao.findById(id);
    }

    public List<permissions> findAll() {
        return permissionsDao.findAll();
    }

    public Optional<permissions> findByResourceAndAction(String resource, String action) {
        return permissionsDao.findAll().stream()
                .filter(p -> p.getResource().equals(resource) && p.getAction().equals(action))
                .findFirst();
    }

    @Transactional
    public permissions update(UUID id, permissions updated) {
        return permissionsDao.findById(id).map(existing -> {
            existing.setResource(updated.getResource());
            existing.setAction(updated.getAction());
            existing.setDescription(updated.getDescription());
            return permissionsDao.save(existing);
        }).orElseThrow(() -> new RuntimeException("Permission not found: " + id));
    }

    @Transactional
    public void deleteById(UUID id) {
        permissionsDao.deleteById(id);
    }
}
