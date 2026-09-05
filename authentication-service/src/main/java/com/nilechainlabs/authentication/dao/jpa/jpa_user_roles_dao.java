package com.nilechainlabs.authentication.dao.jpa;

import com.nilechainlabs.authentication.dao.user_roles_dao;
import com.nilechainlabs.authentication.model.user_roles;
import com.nilechainlabs.authentication.repository.user_roles_repository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@Primary
@RequiredArgsConstructor
public class jpa_user_roles_dao implements user_roles_dao {
    private final user_roles_repository repository;
    @Override public Optional<user_roles> findById(UUID id) { return repository.findById(id); }
    @Override public List<user_roles> findAll() { return repository.findAllByOrderByAssignedAtDesc(); }
    @Override public List<user_roles> findByUserId(UUID userId) { return repository.findByUserId(userId); }
    @Override public user_roles save(user_roles entity) { return repository.save(entity); }
    @Override public void deleteById(UUID id) { repository.deleteById(id); }
    @Override public void deleteByUserId(UUID userId) { repository.deleteByUserId(userId); }
}
