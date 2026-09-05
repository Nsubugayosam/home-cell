package com.nilechainlabs.authentication.repository;

import com.nilechainlabs.authentication.model.auth_sessions;
import com.nilechainlabs.authentication.model.permissions;
import com.nilechainlabs.authentication.model.role_permissions;
import com.nilechainlabs.authentication.model.roles;
import com.nilechainlabs.authentication.model.user_roles;
import com.nilechainlabs.authentication.model.users;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Locks in identity_schema's explicit ON DELETE CASCADE decisions (see V2__deletion_behaviour.sql):
 * a user's sessions and role assignments are ephemeral/junction data with no independent value
 * once the user or role is gone, so they cascade rather than block the deletion.
 */
@SpringBootTest(properties = "eureka.client.enabled=false")
@Testcontainers(disabledWithoutDocker = true)
class DeletionBehaviourTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine");

    @Autowired
    private users_repository usersRepository;

    @Autowired
    private auth_sessions_repository authSessionsRepository;

    @Autowired
    private roles_repository rolesRepository;

    @Autowired
    private permissions_repository permissionsRepository;

    @Autowired
    private role_permissions_repository rolePermissionsRepository;

    @Autowired
    private user_roles_repository userRolesRepository;

    @Test
    void deletingUser_cascadesAuthSessions() {
        users user = usersRepository.saveAndFlush(users.builder()
                .username("delbehav-" + UUID.randomUUID().toString().substring(0, 8))
                .email("delbehav-" + UUID.randomUUID() + "@example.invalid")
                .passwordHash("not-a-real-hash")
                .build());

        auth_sessions session = authSessionsRepository.saveAndFlush(auth_sessions.builder()
                .userId(user.getId())
                .refreshTokenHash("hash-" + UUID.randomUUID())
                .expiresAt(LocalDateTime.now().plusDays(1))
                .build());

        usersRepository.deleteById(user.getId());
        usersRepository.flush();

        assertThat(authSessionsRepository.findById(session.getId())).isEmpty();
    }

    @Test
    void deletingUser_cascadesUserRoles() {
        users user = usersRepository.saveAndFlush(users.builder()
                .username("delbehav-" + UUID.randomUUID().toString().substring(0, 8))
                .email("delbehav-" + UUID.randomUUID() + "@example.invalid")
                .passwordHash("not-a-real-hash")
                .build());
        roles role = rolesRepository.saveAndFlush(
                roles.builder().roleName("TSK246_ROLE_" + UUID.randomUUID()).status("ACTIVE").build());
        user_roles link = userRolesRepository.saveAndFlush(
                user_roles.builder().userId(user.getId()).roleId(role.getId()).build());

        usersRepository.deleteById(user.getId());
        usersRepository.flush();

        assertThat(userRolesRepository.findById(link.getId())).isEmpty();
        // The role itself is untouched — only the junction row is cascaded.
        assertThat(rolesRepository.findById(role.getId())).isPresent();
    }

    @Test
    void deletingRole_cascadesRolePermissionsButLeavesThePermissionItself() {
        roles role = rolesRepository.saveAndFlush(roles.builder()
                .roleName("TSK-246 Test Role " + UUID.randomUUID())
                .status("ACTIVE")
                .build());

        permissions permission = permissionsRepository.saveAndFlush(permissions.builder()
                .resource("TSK246_TEST_RESOURCE")
                .action("VIEW")
                .build());

        rolePermissionsRepository.saveAndFlush(role_permissions.builder()
                .roleId(role.getId())
                .permissionId(permission.getId())
                .build());

        rolesRepository.deleteById(role.getId());
        rolesRepository.flush();

        assertThat(rolePermissionsRepository.findByRoleId(role.getId())).isEmpty();
        assertThat(permissionsRepository.findById(permission.getId())).isPresent();
    }
}
