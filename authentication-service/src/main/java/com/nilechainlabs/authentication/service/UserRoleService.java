package com.nilechainlabs.authentication.service;

import com.nilechainlabs.authentication.dao.user_roles_dao;
import com.nilechainlabs.authentication.model.user_roles;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserRoleService {
    private final user_roles_dao userRolesDao;

    @Transactional
    public user_roles create(user_roles entity) {
        return userRolesDao.save(entity);
    }

    public Optional<user_roles> findById(UUID id) {
        return userRolesDao.findById(id);
    }

    public List<user_roles> findAll() {
        return userRolesDao.findAll();
    }

    public List<user_roles> findByUserId(UUID userId) {
        return userRolesDao.findByUserId(userId);
    }

    public List<user_roles> findByRoleId(UUID roleId) {
        return userRolesDao.findAll().stream()
                .filter(ur -> ur.getRoleId().equals(roleId))
                .collect(Collectors.toList());
    }

    @Transactional
    public void deleteById(UUID id) {
        userRolesDao.deleteById(id);
    }
}
