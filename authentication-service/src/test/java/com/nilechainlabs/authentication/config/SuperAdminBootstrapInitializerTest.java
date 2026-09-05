package com.nilechainlabs.authentication.config;

import com.nilechainlabs.authentication.model.permissions;
import com.nilechainlabs.authentication.model.role_permissions;
import com.nilechainlabs.authentication.model.roles;
import com.nilechainlabs.authentication.model.user_roles;
import com.nilechainlabs.authentication.model.users;
import com.nilechainlabs.authentication.repository.permissions_repository;
import com.nilechainlabs.authentication.repository.role_permissions_repository;
import com.nilechainlabs.authentication.repository.roles_repository;
import com.nilechainlabs.authentication.repository.user_roles_repository;
import com.nilechainlabs.authentication.repository.users_repository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.ApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Without this initializer, a sealed prod deployment (where {@link DemoDataInitializer} is gated
 * off) boots with zero users and zero permission rows — nobody could ever log in to create the
 * first account. This test covers the two things that actually matter: the two configured
 * super-admin accounts get created and linked to {@code SUPER_ADMIN}, which carries every
 * permission in the catalog — plus idempotency, so a restart never duplicates or re-grants what's
 * already there.
 */
class SuperAdminBootstrapInitializerTest {

    private static final String ADMIN1_EMAIL = "admin1@example.com";
    private static final String ADMIN1_PASSWORD = "admin1-secret";
    private static final String ADMIN2_EMAIL = "admin2@example.com";
    private static final String ADMIN2_PASSWORD = "admin2-secret";

    private permissions_repository permissionsRepository;
    private roles_repository rolesRepository;
    private role_permissions_repository rolePermissionsRepository;
    private users_repository userRepository;
    private user_roles_repository userRolesRepository;
    private PasswordEncoder passwordEncoder;
    private SuperAdminBootstrapInitializer initializer;

    private final UUID superAdminRoleId = UUID.randomUUID();
    private final List<permissions> catalog = List.of(
            permissions.builder().id(UUID.randomUUID()).resource("CELL").action("VIEW").build(),
            permissions.builder().id(UUID.randomUUID()).resource("MEMBERSHIP").action("APPROVE").build(),
            permissions.builder().id(UUID.randomUUID()).resource("SYSTEM_CONFIG").action("VIEW").build());

    @BeforeEach
    void setUp() {
        permissionsRepository = mock(permissions_repository.class);
        rolesRepository = mock(roles_repository.class);
        rolePermissionsRepository = mock(role_permissions_repository.class);
        userRepository = mock(users_repository.class);
        userRolesRepository = mock(user_roles_repository.class);
        passwordEncoder = mock(PasswordEncoder.class);

        initializer = new SuperAdminBootstrapInitializer(
                permissionsRepository, rolesRepository, rolePermissionsRepository,
                userRepository, userRolesRepository, passwordEncoder,
                ADMIN1_EMAIL, ADMIN1_PASSWORD, ADMIN2_EMAIL, ADMIN2_PASSWORD);

        when(passwordEncoder.encode(anyString())).thenReturn("hashed");
    }

    @Test
    void freshBoot_createsSuperAdminRoleWithEveryPermissionAndBothAdminAccounts() {
        // Nothing exists yet in the permission catalog.
        when(permissionsRepository.findByResourceAndAction(anyString(), anyString()))
                .thenReturn(Optional.empty());
        when(permissionsRepository.findAll()).thenReturn(catalog);

        roles superAdminRole = roles.builder().id(superAdminRoleId).roleName("SUPER_ADMIN").build();
        when(rolesRepository.findByRoleName("SUPER_ADMIN")).thenReturn(Optional.empty());
        when(rolesRepository.findByRoleName(argThat(n -> n != null && !n.equals("SUPER_ADMIN"))))
                .thenReturn(Optional.empty());
        when(rolesRepository.save(argThatRoleName("SUPER_ADMIN"))).thenReturn(superAdminRole);
        when(rolesRepository.save(argThat(r -> r != null && !"SUPER_ADMIN".equals(r.getRoleName()))))
                .thenAnswer(inv -> {
                    roles requested = inv.getArgument(0);
                    return roles.builder().id(UUID.randomUUID()).roleName(requested.getRoleName()).build();
                });
        when(rolePermissionsRepository.findByRoleId(any())).thenReturn(List.of());

        when(userRepository.findByEmail(ADMIN1_EMAIL)).thenReturn(Optional.empty());
        when(userRepository.findByEmail(ADMIN2_EMAIL)).thenReturn(Optional.empty());
        when(userRepository.existsByUsername(anyString())).thenReturn(false);
        users admin1 = users.builder().id(UUID.randomUUID()).email(ADMIN1_EMAIL).build();
        users admin2 = users.builder().id(UUID.randomUUID()).email(ADMIN2_EMAIL).build();
        when(userRepository.save(any(users.class))).thenReturn(admin1, admin2);
        when(userRolesRepository.findByUserId(any())).thenReturn(List.of());

        initializer.run(mock(ApplicationArguments.class));

        // The permission catalog got seeded (a real count assertion would be brittle against the
        // catalog's own future growth — bound-check that it actually ran, not an exact count).
        verify(permissionsRepository, atLeast(10)).save(any(permissions.class));

        // All five standing roles created, SUPER_ADMIN granted EVERY permission returned by
        // findAll() — this is the user-facing guarantee: "the super admins have all the permissions."
        verify(rolesRepository).save(argThatRoleName("SUPER_ADMIN"));
        verify(rolesRepository).save(argThatRoleName("ADMIN"));
        verify(rolesRepository).save(argThatRoleName("CELL_COORDINATOR"));
        verify(rolesRepository).save(argThatRoleName("CELL_LEADER"));
        verify(rolesRepository).save(argThatRoleName("MEMBER"));
        verify(rolePermissionsRepository, times(catalog.size()))
                .save(argThat(rp -> rp != null && rp.getRoleId().equals(superAdminRoleId)));

        // Both configured admin accounts created, encoded with their own configured password,
        // and linked to the super-admin role.
        verify(passwordEncoder, atLeastOnce()).encode(ADMIN1_PASSWORD);
        verify(passwordEncoder, atLeastOnce()).encode(ADMIN2_PASSWORD);
        verify(userRepository, times(2)).save(any(users.class));
        verify(userRolesRepository).save(argThat(ur -> ur != null && ur.getUserId().equals(admin1.getId())
                && ur.getRoleId().equals(superAdminRoleId)));
        verify(userRolesRepository).save(argThat(ur -> ur != null && ur.getUserId().equals(admin2.getId())
                && ur.getRoleId().equals(superAdminRoleId)));
    }

    @Test
    void secondBoot_isFullyIdempotent_noDuplicateRoleCreationOrRegrant() {
        // Every permission in the catalog already exists (with a persisted id).
        when(permissionsRepository.findByResourceAndAction(anyString(), anyString()))
                .thenAnswer(inv -> Optional.of(permissions.builder()
                        .id(UUID.randomUUID())
                        .resource(inv.getArgument(0))
                        .action(inv.getArgument(1))
                        .build()));
        when(permissionsRepository.findAll()).thenReturn(catalog);

        // Every standing role already exists, and each already has exactly the catalog
        // permissions it's entitled to linked (mirroring SuperAdminBootstrapInitializer's own
        // per-role permission sets, restricted to this test's 3-permission catalog):
        // SUPER_ADMIN/ADMIN get all 3, CELL_COORDINATOR/CELL_LEADER get CELL:VIEW +
        // MEMBERSHIP:APPROVE, MEMBER gets none of these 3.
        java.util.Map<String, java.util.Set<String>> roleCatalogKeys = java.util.Map.of(
                "SUPER_ADMIN", java.util.Set.of("CELL:VIEW", "MEMBERSHIP:APPROVE", "SYSTEM_CONFIG:VIEW"),
                "ADMIN", java.util.Set.of("CELL:VIEW", "MEMBERSHIP:APPROVE", "SYSTEM_CONFIG:VIEW"),
                "CELL_COORDINATOR", java.util.Set.of("CELL:VIEW", "MEMBERSHIP:APPROVE"),
                "CELL_LEADER", java.util.Set.of("CELL:VIEW", "MEMBERSHIP:APPROVE"),
                "MEMBER", java.util.Set.of());

        List<roles> allRoles = new ArrayList<>();
        for (String name : List.of("SUPER_ADMIN", "ADMIN", "CELL_COORDINATOR", "CELL_LEADER", "MEMBER")) {
            UUID id = "SUPER_ADMIN".equals(name) ? superAdminRoleId : UUID.randomUUID();
            roles role = roles.builder().id(id).roleName(name).build();
            allRoles.add(role);
            when(rolesRepository.findByRoleName(name)).thenReturn(Optional.of(role));

            java.util.Set<String> keys = roleCatalogKeys.get(name);
            List<role_permissions> existingLinks = catalog.stream()
                    .filter(p -> keys.contains(p.getResource() + ":" + p.getAction()))
                    .map(p -> role_permissions.builder().roleId(id).permissionId(p.getId()).build())
                    .toList();
            when(rolePermissionsRepository.findByRoleId(id)).thenReturn(existingLinks);
        }

        users admin1 = users.builder().id(UUID.randomUUID()).email(ADMIN1_EMAIL).build();
        users admin2 = users.builder().id(UUID.randomUUID()).email(ADMIN2_EMAIL).build();
        when(userRepository.findByEmail(ADMIN1_EMAIL)).thenReturn(Optional.of(admin1));
        when(userRepository.findByEmail(ADMIN2_EMAIL)).thenReturn(Optional.of(admin2));
        when(userRolesRepository.findByUserId(admin1.getId()))
                .thenReturn(List.of(user_roles.builder().userId(admin1.getId()).roleId(superAdminRoleId).build()));
        when(userRolesRepository.findByUserId(admin2.getId()))
                .thenReturn(List.of(user_roles.builder().userId(admin2.getId()).roleId(superAdminRoleId).build()));

        initializer.run(mock(ApplicationArguments.class));

        // No *new* permission row is inserted. seedPermissions() may still re-save an existing
        // row whose stored description has drifted from the catalog — the guarantee under test is
        // "no duplicate creation", expressed as: nothing saved without an id.
        verify(permissionsRepository, never()).save(argThat(p -> p != null && p.getId() == null));
        verify(rolesRepository, never()).save(any(roles.class));
        verify(rolePermissionsRepository, never()).save(any(role_permissions.class));
        verify(userRolesRepository, never()).save(any(user_roles.class));

        // Existing bootstrap accounts are not rewritten on restart.
        verify(userRepository, never()).save(any(users.class));
        verify(passwordEncoder, never()).encode(anyString());

        assertThat(allRoles).hasSize(5);
    }

    private roles argThatRoleName(String expected) {
        return org.mockito.ArgumentMatchers.argThat(r -> r != null && expected.equals(r.getRoleName()));
    }
}
