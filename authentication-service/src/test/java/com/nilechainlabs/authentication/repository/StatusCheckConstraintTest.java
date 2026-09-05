package com.nilechainlabs.authentication.repository;

import com.nilechainlabs.authentication.model.roles;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Inserting an invalid status is refused by the database. Uses roles — chk_roles_status — as the
 * representative status column for identity_schema (see V1__init.sql).
 */
@SpringBootTest(properties = "eureka.client.enabled=false")
@Testcontainers(disabledWithoutDocker = true)
class StatusCheckConstraintTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine");

    @Autowired
    private roles_repository rolesRepository;

    @Test
    void invalidStatus_isRefusedByTheDatabase() {
        roles role = roles.builder()
                .roleName("TEST_ROLE_" + UUID.randomUUID())
                .status("ARCHIVED") // not a member of roles' vocabulary
                .build();

        assertThatThrownBy(() -> rolesRepository.saveAndFlush(role))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("chk_roles_status");
    }

    @Test
    void validStatus_isAccepted() {
        roles role = roles.builder()
                .roleName("TEST_ROLE_" + UUID.randomUUID())
                .status("ACTIVE")
                .build();

        roles saved = rolesRepository.saveAndFlush(role);

        assertThat(saved.getId()).isNotNull();
    }
}
