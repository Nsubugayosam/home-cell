package com.nilechainlabs.authentication.dao;

import com.nilechainlabs.authentication.model.users;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface users_dao {
    Optional<users> findById(UUID id);
    List<users> findAll();
    users save(users entity);
    void deleteById(UUID id);
}
