package com.nilechainlabs.authentication.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Regression baseline for {@link JwtUtils} — minimal claims per Document 8:
 * {@code sub}/{@code userId}/{@code username}/{@code authorities}/{@code roles} only.
 */
class JwtUtilsTest {

    // Self-contained test secret (JwtUtils is constructed directly here, not via Spring context,
    // so this doesn't need to match any application.yml value) — 68 UTF-8 bytes, comfortably over
    // HS512's 512-bit minimum key length.
    private static final String TEST_SECRET =
            "TEST-ONLY-JWT-SECRET-DO-NOT-USE-IN-PRODUCTION-0123456789ABCDEFGHIJKL";

    private JwtUtils jwtUtils;

    @BeforeEach
    void setUp() {
        jwtUtils = new JwtUtils();
        ReflectionTestUtils.setField(jwtUtils, "jwtSecret", TEST_SECRET);
        ReflectionTestUtils.setField(jwtUtils, "jwtExpirationMs", 3600_000);
    }

    @Test
    void generatesAValidatableToken() {
        String token = jwtUtils.generateToken("user@example.com", UUID.randomUUID(), "user1", List.of());
        assertThat(jwtUtils.validateJwtToken(token)).isTrue();
    }

    @Test
    void rejectsAGarbageToken() {
        assertThat(jwtUtils.validateJwtToken("not-a-real-jwt")).isFalse();
    }

    @Test
    void rejectsAnExpiredToken() {
        ReflectionTestUtils.setField(jwtUtils, "jwtExpirationMs", -1000);
        String token = jwtUtils.generateToken("user@example.com", UUID.randomUUID(), "user1", List.of());
        assertThat(jwtUtils.validateJwtToken(token)).isFalse();
    }

    @Test
    void extractsSubjectAsEmail() {
        String token = jwtUtils.generateToken("someone@example.com", UUID.randomUUID(), "someone", List.of());
        assertThat(jwtUtils.getEmailFromJwtToken(token)).isEqualTo("someone@example.com");
    }

    @Test
    void extractsUsername() {
        String token = jwtUtils.generateToken("someone@example.com", UUID.randomUUID(), "the-username", List.of());
        assertThat(jwtUtils.getUsernameFromJwtToken(token)).isEqualTo("the-username");
    }

    @Test
    void extractsUserId() {
        UUID userId = UUID.randomUUID();
        String token = jwtUtils.generateToken("u@example.com", userId, "u", List.of());
        assertThat(jwtUtils.getUserIdFromJwtToken(token)).isEqualTo(userId);
    }

    @Test
    void extractsAuthorities() {
        String token = jwtUtils.generateToken("u@example.com", UUID.randomUUID(), "u",
                List.of("CELL:VIEW", "MEMBERSHIP:APPROVE"));
        assertThat(jwtUtils.getAuthoritiesFromJwtToken(token))
                .containsExactly("CELL:VIEW", "MEMBERSHIP:APPROVE");
    }

    @Test
    void authoritiesAreEmptyWhenNoneGranted() {
        String token = jwtUtils.generateToken("u@example.com", UUID.randomUUID(), "u", List.of());
        assertThat(jwtUtils.getAuthoritiesFromJwtToken(token)).isEmpty();
    }

    @Test
    void extractsRoles() {
        String token = jwtUtils.generateToken("u@example.com", UUID.randomUUID(), "u",
                List.of("CELL:VIEW"), List.of("CELL_LEADER", "MEMBER"));
        assertThat(jwtUtils.getRolesFromJwtToken(token)).containsExactly("CELL_LEADER", "MEMBER");
        assertThat(jwtUtils.getRoleFromJwtToken(token)).isEqualTo("CELL_LEADER");
    }

    @Test
    void rolesAreEmptyWhenNoneAssigned() {
        String token = jwtUtils.generateToken("u@example.com", UUID.randomUUID(), "u", List.of());
        assertThat(jwtUtils.getRolesFromJwtToken(token)).isEmpty();
        assertThat(jwtUtils.getRoleFromJwtToken(token)).isNull();
    }

    @Test
    void getJwtExpirationMsReturnsConfiguredValue() {
        ReflectionTestUtils.setField(jwtUtils, "jwtExpirationMs", 12345);
        assertThat(jwtUtils.getJwtExpirationMs()).isEqualTo(12345);
    }
}
