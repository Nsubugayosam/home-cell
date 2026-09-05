package com.nilechainlabs.authentication.dao;

import com.nilechainlabs.authentication.model.permissions;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface permissions_dao {
    Optional<permissions> findById(UUID id);
    List<permissions> findAll();
    permissions save(permissions entity);
    void deleteById(UUID id);
}
