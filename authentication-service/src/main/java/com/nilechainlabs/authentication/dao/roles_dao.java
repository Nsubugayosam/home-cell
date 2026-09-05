package com.nilechainlabs.authentication.dao;

import com.nilechainlabs.authentication.model.roles;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface roles_dao {
    Optional<roles> findById(UUID id);
    List<roles> findAll();
    roles save(roles entity);
    void deleteById(UUID id);
}
