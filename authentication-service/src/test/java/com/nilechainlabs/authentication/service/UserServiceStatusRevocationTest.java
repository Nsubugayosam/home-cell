package com.nilechainlabs.authentication.service;

import com.nilechainlabs.authentication.kafka.EventPublisher;
import com.nilechainlabs.authentication.dao.role_permissions_dao;
import com.nilechainlabs.authentication.dao.user_roles_dao;
import com.nilechainlabs.authentication.dao.users_dao;
import com.nilechainlabs.authentication.dto.UserRequest;
import com.nilechainlabs.authentication.model.roles;
import com.nilechainlabs.authentication.model.users;
import com.nilechainlabs.authentication.repository.roles_repository;
import com.nilechainlabs.authentication.repository.users_repository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Immediate mid-session lockout: moving a user out of ACTIVE — via the dedicated status endpoint
 * or the generic user-edit endpoint — must revoke every live refresh session for that user at
 * once, so no logged-in device can silently refresh its way back in. Reactivation (→ ACTIVE)
 * deliberately revokes nothing: login already re-checks status from the DB.
 */
class UserServiceStatusRevocationTest {

    private users_dao usersDao;
    private user_roles_dao userRolesDao;
    private RoleService roleService;
    private LoginHistoryService loginHistoryService;
    private EventPublisher eventPublisher;
    private SessionService sessionService;
    private UserService userService;

    private users targetUser;

    @BeforeEach
    void setUp() {
        usersDao = mock(users_dao.class);
        userRolesDao = mock(user_roles_dao.class);
        roleService = mock(RoleService.class);
        loginHistoryService = mock(LoginHistoryService.class);
        eventPublisher = mock(EventPublisher.class);
        sessionService = mock(SessionService.class);

        userService = new UserService(
                usersDao,
                userRolesDao,
                roleService,
                mock(PasswordEncoder.class),
                mock(roles_repository.class),
                mock(users_repository.class),
                mock(role_permissions_dao.class),
                mock(PermissionService.class),
                loginHistoryService,
                eventPublisher,
                mock(PasswordPolicyService.class),
                sessionService);

        targetUser = users.builder()
                .id(UUID.randomUUID())
                .username("member1")
                .email("member1@example.com")
                .status("ACTIVE")
                .build();

        when(usersDao.findById(targetUser.getId())).thenReturn(Optional.of(targetUser));
        when(usersDao.save(any(users.class))).thenAnswer(invocation -> invocation.getArgument(0));
        // toEnrichedResponse resolves roles for the response payload.
        when(userRolesDao.findByUserId(any(UUID.class))).thenReturn(List.of());
        when(roleService.findAll()).thenReturn(List.<roles>of());
    }

    @Test
    void suspendingUserRevokesAllActiveSessionsImmediately() {
        userService.changeStatus(targetUser.getId(), "SUSPENDED", "policy breach",
                UUID.randomUUID(), "127.0.0.1", "ua");

        verify(sessionService).revokeAllForUser(eq(targetUser.getId()), isNull(),
                eq(SessionService.REASON_USER_REVOKED));
    }

    @Test
    void deactivatingViaGenericUpdateAlsoRevokesSessions() {
        UserRequest request = UserRequest.builder().status("INACTIVE").build();

        userService.update(targetUser.getId(), request);

        verify(sessionService).revokeAllForUser(eq(targetUser.getId()), isNull(),
                eq(SessionService.REASON_USER_REVOKED));
        assertThat(targetUser.getStatus()).isEqualTo("INACTIVE");
    }

    @Test
    void reactivatingUserDoesNotRevokeAnything() {
        targetUser.setStatus("SUSPENDED");

        userService.changeStatus(targetUser.getId(), "ACTIVE", null,
                UUID.randomUUID(), "127.0.0.1", "ua");

        verify(sessionService, never()).revokeAllForUser(any(UUID.class), any(UUID.class), any(String.class));
    }
}
