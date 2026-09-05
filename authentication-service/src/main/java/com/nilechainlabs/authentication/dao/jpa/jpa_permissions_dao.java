package com.nilechainlabs.authentication.dao.jpa;

import com.nilechainlabs.authentication.dao.permissions_dao;
import com.nilechainlabs.authentication.model.permissions;
import com.nilechainlabs.authentication.repository.permissions_repository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@Primary
@RequiredArgsConstructor
public class jpa_permissions_dao implements permissions_dao {
    private final permissions_repository repository;
    @Override public Optional<permissions> findById(UUID id) { return repository.findById(id); }
    @Override public List<permissions> findAll() { return repository.findAllByOrderByCreatedAtDesc(); }
    @Override public permissions save(permissions entity) { return repository.save(entity); }
    @Override public void deleteById(UUID id) { repository.deleteById(id); }
}
