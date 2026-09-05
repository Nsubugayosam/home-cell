package com.nilechainlabs.authentication.dao.jpa;

import com.nilechainlabs.authentication.dao.role_permissions_dao;
import com.nilechainlabs.authentication.model.role_permissions;
import com.nilechainlabs.authentication.repository.role_permissions_repository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@Primary
@RequiredArgsConstructor
public class jpa_role_permissions_dao implements role_permissions_dao {
    private final role_permissions_repository repository;
    @Override public Optional<role_permissions> findById(UUID id) { return repository.findById(id); }
        @Override public List<role_permissions> findAll() { return repository.findAllByOrderByAssignedAtDesc(); }
    @Override public List<role_permissions> findByRoleId(UUID roleId) { return repository.findByRoleId(roleId); }
    @Override public role_permissions save(role_permissions entity) { return repository.save(entity); }
    @Override public void deleteById(UUID id) { repository.deleteById(id); }
    @Override public void deleteByRoleId(UUID roleId) { repository.deleteByRoleId(roleId); }
}
