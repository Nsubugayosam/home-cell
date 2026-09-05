package com.nilechainlabs.authentication.dao.jpa;

import com.nilechainlabs.authentication.dao.users_dao;
import com.nilechainlabs.authentication.model.users;
import com.nilechainlabs.authentication.repository.users_repository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@Primary
@RequiredArgsConstructor
public class jpa_users_dao implements users_dao {
    private final users_repository repository;
    @Override public Optional<users> findById(UUID id) { return repository.findById(id); }
    @Override public List<users> findAll() { return repository.findAllByOrderByCreatedAtDesc(); }
    @Override public users save(users entity) { return repository.save(entity); }
    @Override public void deleteById(UUID id) { repository.deleteById(id); }
}
