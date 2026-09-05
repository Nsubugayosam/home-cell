package com.nilechainlabs.authentication.dao.jpa;

import com.nilechainlabs.authentication.dao.roles_dao;
import com.nilechainlabs.authentication.model.roles;
import com.nilechainlabs.authentication.repository.roles_repository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@Primary
@RequiredArgsConstructor
public class jpa_roles_dao implements roles_dao {
    private final roles_repository repository;
    @Override public Optional<roles> findById(UUID id) { return repository.findById(id); }
    @Override public List<roles> findAll() { return repository.findAllByOrderByCreatedAtDesc(); }
    @Override public roles save(roles entity) { return repository.save(entity); }
    @Override public void deleteById(UUID id) { repository.deleteById(id); }
}
