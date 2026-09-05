package com.nilechainlabs.authentication.config;

import java.util.List;
import java.util.Locale;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.nilechainlabs.authentication.model.roles;
import com.nilechainlabs.authentication.model.user_roles;
import com.nilechainlabs.authentication.model.users;
import com.nilechainlabs.authentication.repository.roles_repository;
import com.nilechainlabs.authentication.repository.user_roles_repository;
import com.nilechainlabs.authentication.repository.users_repository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Seeds a handful of demo Home Cell users, one per non-super-admin role, so a freshly booted dev
 * environment has something to log in as beyond the two {@link SuperAdminBootstrapInitializer}
 * accounts. Gated {@code @Profile("!prod")} + {@code app.seed-demo-data} (default true) — never
 * runs against a real deployment. {@code SuperAdminBootstrapInitializer} runs first
 * ({@code @Order(0)}) so the role catalog this depends on already exists.
 */
@Slf4j
@Profile("!prod")
@Component
@ConditionalOnProperty(prefix = "app", name = "seed-demo-data", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class DemoDataInitializer implements ApplicationRunner {

    private static final String SEEDED_PASSWORD = "Password123!";

    private record DemoUser(String roleName, String username, String email, String firstName, String lastName) {
    }

    private static final List<DemoUser> DEMO_USERS = List.of(
            new DemoUser("ADMIN", "demo.admin", "demo.admin@example.com", "Demo", "Admin"),
            new DemoUser("CELL_COORDINATOR", "demo.coordinator", "demo.coordinator@example.com", "Demo", "Coordinator"),
            new DemoUser("CELL_LEADER", "demo.leader", "demo.leader@example.com", "Demo", "Leader"),
            new DemoUser("MEMBER", "demo.member", "demo.member@example.com", "Demo", "Member")
    );

    private final users_repository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final roles_repository rolesRepository;
    private final user_roles_repository userRolesRepository;

    @Override
    public void run(ApplicationArguments args) {
        log.info("Seeding authentication-service demo data...");

        for (DemoUser demoUser : DEMO_USERS) {
            roles role = rolesRepository.findByRoleName(demoUser.roleName())
                    .orElseThrow(() -> new IllegalStateException(
                            "Role not seeded (expected SuperAdminBootstrapInitializer to run first): "
                                    + demoUser.roleName()));
            ensureDemoAccount(demoUser, role);
        }

        log.info("authentication-service demo data seeded successfully.");
    }

    private void ensureDemoAccount(DemoUser demoUser, roles role) {
        users account = userRepository.findByEmail(demoUser.email()).orElseGet(() -> {
            users created = users.builder()
                    .username(uniqueUsername(demoUser.username()))
                    .email(demoUser.email())
                    .passwordHash(passwordEncoder.encode(SEEDED_PASSWORD))
                    .firstName(demoUser.firstName())
                    .lastName(demoUser.lastName())
                    .status("ACTIVE")
                    .forcePasswordChange(true)
                    .build();
            users saved = userRepository.save(created);
            log.info("Demo account provisioned for role {}: username={}, email={}, password={}",
                    role.getRoleName(), saved.getUsername(), saved.getEmail(), SEEDED_PASSWORD);
            return saved;
        });

        boolean hasRole = userRolesRepository.findByUserId(account.getId()).stream()
                .anyMatch(link -> link.getRoleId().equals(role.getId()));
        if (!hasRole) {
            userRolesRepository.save(user_roles.builder()
                    .userId(account.getId())
                    .roleId(role.getId())
                    .build());
            log.info("Assigned role {} to demo account {}", role.getRoleName(), account.getEmail());
        }
    }

    private String uniqueUsername(String base) {
        String candidate = sanitizeToken(base).toLowerCase(Locale.ROOT);
        if (!userRepository.existsByUsername(candidate)) {
            return candidate;
        }
        int suffix = 1;
        while (userRepository.existsByUsername(candidate + suffix)) {
            suffix++;
        }
        return candidate + suffix;
    }

    private String sanitizeToken(String raw) {
        if (raw == null || raw.isBlank()) {
            return "account";
        }
        return raw.replaceAll("[^A-Za-z0-9._-]", "");
    }
}
