package com.nilechainlabs.authentication.repository;

import com.nilechainlabs.authentication.model.users;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Guards against regressions where forcePasswordChange flips in service code but is not durable in
 * the database across process restarts.
 */
@SpringBootTest(properties = "eureka.client.enabled=false")
@Testcontainers(disabledWithoutDocker = true)
class ForcePasswordChangePersistenceTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine");

    @Autowired
    private users_repository usersRepository;

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    void forcePasswordChangeFalse_isDurablyPersistedAfterFlushAndReload() {
        users user = usersRepository.saveAndFlush(users.builder()
                .username("fpcuser-" + UUID.randomUUID().toString().substring(0, 8))
                .email("fpc-" + UUID.randomUUID() + "@example.invalid")
                .passwordHash("hashed-password")
                .status("ACTIVE")
                .forcePasswordChange(true)
                .build());

        user.setForcePasswordChange(false);
        usersRepository.saveAndFlush(user);

        // Simulate service restart semantics: clear first-level cache and read fresh from DB.
        entityManager.clear();

        users reloaded = usersRepository.findById(user.getId()).orElseThrow();
        assertThat(reloaded.getForcePasswordChange()).isFalse();
    }
}
