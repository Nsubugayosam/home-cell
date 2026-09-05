package com.nilechainlabs.authentication.repository;

import com.nilechainlabs.authentication.config.JpaAuditingConfig;
import com.nilechainlabs.authentication.model.permissions;
import com.nilechainlabs.authentication.model.role_permissions;
import com.nilechainlabs.authentication.model.roles;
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
 * {@code identity_schema.role_permissions} records the grant actor (createdBy), populated
 * automatically by Spring Data JPA Auditing ({@link JpaAuditingConfig}) — a provable audit trail
 * of who granted a permission to a role, not just when ({@code assignedAt}).
 */
@SpringBootTest(properties = "eureka.client.enabled=false")
@Testcontainers(disabledWithoutDocker = true)
class RolePermissionsAutoPopulationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine");

    @Autowired
    private roles_repository rolesRepository;

    @Autowired
    private permissions_repository permissionsRepository;

    @Autowired
    private role_permissions_repository rolePermissionsRepository;

    @Test
    void grantingAPermission_stampsTheGrantActorWithoutServiceCodeSettingIt() {
        roles role = rolesRepository.saveAndFlush(
                roles.builder().roleName("TEST_ROLE_" + UUID.randomUUID()).status("ACTIVE").build());
        permissions permission = permissionsRepository.saveAndFlush(
                permissions.builder().resource("TEST_RESOURCE").action("VIEW").build());

        role_permissions grant = role_permissions.builder()
                .roleId(role.getId())
                .permissionId(permission.getId())
                .build();

        role_permissions saved = rolePermissionsRepository.saveAndFlush(grant);

        // No HTTP request/JWT in this test context, so the auditor falls back to the SYSTEM actor.
        assertThat(saved.getCreatedBy()).isEqualTo(JpaAuditingConfig.SYSTEM_ACTOR_ID);
        assertThat(saved.getAssignedAt()).isNotNull();
    }
}
