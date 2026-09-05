package com.nilechainlabs.authentication.dao;

import com.nilechainlabs.authentication.model.user_roles;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface user_roles_dao {
    Optional<user_roles> findById(UUID id);
    List<user_roles> findAll();
    List<user_roles> findByUserId(UUID userId);
    user_roles save(user_roles entity);
    void deleteById(UUID id);
    void deleteByUserId(UUID userId);
}
