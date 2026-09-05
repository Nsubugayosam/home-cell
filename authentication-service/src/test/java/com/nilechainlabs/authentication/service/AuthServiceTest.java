package com.nilechainlabs.authentication.service;

import com.nilechainlabs.authentication.exception.AccountNotActiveException;
import com.nilechainlabs.authentication.kafka.EventPublisher;
import com.nilechainlabs.authentication.kafka.KafkaTopicConstants;
import com.nilechainlabs.authentication.events.AccountLockedEvent;
import com.nilechainlabs.authentication.events.NotificationRequestedEvent;
import com.nilechainlabs.authentication.config.JwtUtils;
import com.nilechainlabs.authentication.model.login_history;
import com.nilechainlabs.authentication.model.users;
import com.nilechainlabs.authentication.repository.roles_repository;
import com.nilechainlabs.authentication.repository.users_repository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Regression baseline for {@link AuthService}. Covers the login/lockout/OTP flows.
 */
class AuthServiceTest {

    private static final String EMAIL = "user@example.com";
    private static final String PASSWORD = "correct-password";
    private static final String PASSWORD_HASH = "hashed";

    private users_repository usersRepository;
    private roles_repository rolesRepository;
    private PasswordEncoder passwordEncoder;
    private UserRoleService userRoleService;
    private RolePermissionService rolePermissionService;
    private PermissionService permissionService;
    private JwtUtils jwtUtils;
    private EventPublisher eventPublisher;
    private SessionService sessionService;
    private LoginHistoryService loginHistoryService;
    private PasswordPolicyService passwordPolicyService;
    private AuthService authService;

    private users activeUser;

    @BeforeEach
    void setUp() {
        usersRepository = mock(users_repository.class);
        rolesRepository = mock(roles_repository.class);
        passwordEncoder = mock(PasswordEncoder.class);
        userRoleService = mock(UserRoleService.class);
        rolePermissionService = mock(RolePermissionService.class);
        permissionService = mock(PermissionService.class);
        jwtUtils = mock(JwtUtils.class);
        eventPublisher = mock(EventPublisher.class);
        sessionService = mock(SessionService.class);
        loginHistoryService = mock(LoginHistoryService.class);
        passwordPolicyService = mock(PasswordPolicyService.class);

        authService = new AuthService(usersRepository, rolesRepository,
                passwordEncoder, userRoleService, rolePermissionService, permissionService,
                jwtUtils, eventPublisher, sessionService, loginHistoryService, passwordPolicyService);

        // @Value-backed fields aren't populated outside a Spring context — set them explicitly to
        // match application.yml's defaults.
        ReflectionTestUtils.setField(authService, "otpExpirySeconds", 300L);
        ReflectionTestUtils.setField(authService, "maxFailedAttempts", 5);
        ReflectionTestUtils.setField(authService, "failedAttemptWindowMinutes", 15);
        ReflectionTestUtils.setField(authService, "lockDurationMinutes", 15);
        ReflectionTestUtils.setField(authService, "enable2faAuth", true);

        activeUser = users.builder()
                .id(UUID.randomUUID())
                .username("user1")
                .email(EMAIL)
                .passwordHash(PASSWORD_HASH)
                .status("ACTIVE")
                .build();

        when(userRoleService.findByUserId(any())).thenReturn(List.of());
    }

    @Test
    void requestOtpThrowsAndRecordsFailureForUnknownEmail() {
        when(usersRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.requestOtp(EMAIL, PASSWORD, "1.2.3.4", "ua"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Invalid email or password");

        verify(loginHistoryService).record(eq(null), eq(EMAIL), eq(login_history.LOGIN_FAILED), any(), any(), any());
        verify(passwordEncoder, never()).matches(any(), any());
    }

    @Test
    void requestOtpRejectsALockedAccountWithoutCheckingPassword() {
        activeUser.setLockedUntil(LocalDateTime.now().plusMinutes(10));
        when(usersRepository.findByEmail(EMAIL)).thenReturn(Optional.of(activeUser));

        assertThatThrownBy(() -> authService.requestOtp(EMAIL, PASSWORD, "1.2.3.4", "ua"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("locked");

        verify(passwordEncoder, never()).matches(any(), any());
    }

    @Test
    void requestOtpLocksAccountOnFifthFailedAttemptWithinWindow() {
        when(usersRepository.findByEmail(EMAIL)).thenReturn(Optional.of(activeUser));
        when(passwordEncoder.matches(PASSWORD, PASSWORD_HASH)).thenReturn(false);
        when(loginHistoryService.recentFailedAttempts(eq(EMAIL), any())).thenReturn(5L);

        assertThatThrownBy(() -> authService.requestOtp(EMAIL, PASSWORD, "1.2.3.4", "ua"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("locked");

        verify(usersRepository).save(argThatLockedUntilIsSet());
        verify(loginHistoryService).record(eq(activeUser.getId()), eq(EMAIL), eq(login_history.ACCOUNT_LOCKED), any(), any(), any());
        verify(eventPublisher).publish(anyString(), anyString(), any(AccountLockedEvent.class));
    }

    @Test
    void requestOtpRejectsWrongPasswordBelowLockoutThresholdWithoutLocking() {
        when(usersRepository.findByEmail(EMAIL)).thenReturn(Optional.of(activeUser));
        when(passwordEncoder.matches(PASSWORD, PASSWORD_HASH)).thenReturn(false);
        when(loginHistoryService.recentFailedAttempts(eq(EMAIL), any())).thenReturn(2L);

        assertThatThrownBy(() -> authService.requestOtp(EMAIL, PASSWORD, "1.2.3.4", "ua"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Invalid email or password");

        verify(usersRepository, never()).save(any());
    }

    @Test
    void requestOtpRejectsAnInactiveAccount() {
        activeUser.setStatus("SUSPENDED");
        when(usersRepository.findByEmail(EMAIL)).thenReturn(Optional.of(activeUser));
        when(passwordEncoder.matches(PASSWORD, PASSWORD_HASH)).thenReturn(true);

        assertThatThrownBy(() -> authService.requestOtp(EMAIL, PASSWORD, "1.2.3.4", "ua"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("not active");
    }

    @Test
    void requestOtpReturnsOtpSessionWhen2faEnabled() {
        when(usersRepository.findByEmail(EMAIL)).thenReturn(Optional.of(activeUser));
        when(passwordEncoder.matches(PASSWORD, PASSWORD_HASH)).thenReturn(true);

        Object result = authService.requestOtp(EMAIL, PASSWORD, "1.2.3.4", "ua");

        assertThat(result).isInstanceOf(AuthService.OtpRequestResult.class);
        verify(jwtUtils, never()).generateToken(any(), any(), any(), any(), any());
    }

    @Test
    void requestOtpCompletesLoginDirectlyWhen2faDisabled() {
        ReflectionTestUtils.setField(authService, "enable2faAuth", false);
        when(usersRepository.findByEmail(EMAIL)).thenReturn(Optional.of(activeUser));
        when(usersRepository.findById(activeUser.getId())).thenReturn(Optional.of(activeUser));
        when(passwordEncoder.matches(PASSWORD, PASSWORD_HASH)).thenReturn(true);
        when(jwtUtils.generateToken(any(), any(), any(), any(), any()))
                .thenReturn("a.jwt.token");
        when(jwtUtils.getJwtExpirationMs()).thenReturn(3600_000);
        when(sessionService.issue(any(), any(), any()))
                .thenReturn(new SessionService.IssuedSession(UUID.randomUUID(), "raw-refresh"));

        Object result = authService.requestOtp(EMAIL, PASSWORD, "1.2.3.4", "ua");

        assertThat(result).isInstanceOf(AuthService.LoginResponse.class);
        AuthService.LoginResponse response = (AuthService.LoginResponse) result;
        assertThat(response.token()).isEqualTo("a.jwt.token");
        assertThat(response.userId()).isEqualTo(activeUser.getId());
        verify(loginHistoryService).record(eq(activeUser.getId()), eq(EMAIL), eq(login_history.LOGIN_SUCCESS), any(), any(), any());
    }

    @Test
    void verifyOtpRejectsWrongCodeAndPreservesTheSession() {
        Object requestResult = requestOtpWith2faEnabled();
        String sessionId = ((AuthService.OtpRequestResult) requestResult).sessionId();

        assertThatThrownBy(() -> authService.verifyOtp(sessionId, "000000", "1.2.3.4", "ua"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Invalid OTP");

        verify(loginHistoryService).record(eq(activeUser.getId()), eq(EMAIL), eq(login_history.OTP_FAILED), any(), any(), any());

        // Session must still be usable after one wrong attempt (not consumed).
        assertThatThrownBy(() -> authService.verifyOtp(sessionId, "111111", "1.2.3.4", "ua"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Invalid OTP");
    }

    @Test
    void verifyOtpRejectsAnUnknownSession() {
        assertThatThrownBy(() -> authService.verifyOtp(UUID.randomUUID().toString(), "123456", "1.2.3.4", "ua"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("No OTP requested");
    }

    @Test
    void resetPasswordClearsForcePasswordChangeAndRevokesSessions() {
        activeUser.setForcePasswordChange(true);
        when(usersRepository.findByEmail(EMAIL)).thenReturn(Optional.of(activeUser));
        when(passwordEncoder.matches("NewStrongPassword#1", PASSWORD_HASH)).thenReturn(false);
        when(passwordEncoder.encode("NewStrongPassword#1")).thenReturn("new-hash");
        when(sessionService.revokeAllForUser(activeUser.getId(), null, SessionService.REASON_PASSWORD_CHANGED))
                .thenReturn(2);

        authService.sendForgotPasswordCode(EMAIL);

        ArgumentCaptor<NotificationRequestedEvent> eventCaptor = ArgumentCaptor.forClass(NotificationRequestedEvent.class);
        verify(eventPublisher).publish(eq(KafkaTopicConstants.NOTIFICATION_EVENTS), eq(activeUser.getId().toString()), eventCaptor.capture());
        String code = String.valueOf(eventCaptor.getValue().getTemplateVariables().get("resetCode"));

        authService.verifyForgotPasswordCode(EMAIL, code);
        Object result = authService.resetPassword(EMAIL, "NewStrongPassword#1", "1.2.3.4", "ua");

        assertThat(result).isEqualTo(java.util.Map.of("message", "Password reset successfully"));
        verify(usersRepository).save(org.mockito.ArgumentMatchers.argThat(user -> user != null
                && !Boolean.TRUE.equals(user.getForcePasswordChange())
                && "new-hash".equals(user.getPasswordHash())
                && user.getPasswordChangedAt() != null
                && user.getLockedUntil() == null));
        verify(sessionService).revokeAllForUser(activeUser.getId(), null, SessionService.REASON_PASSWORD_CHANGED);
    }

    @Test
    void changePasswordClearsForcePasswordChangeAndRevokesSessions() {
        activeUser.setForcePasswordChange(true);
        when(usersRepository.findByEmail(EMAIL)).thenReturn(Optional.of(activeUser));
        when(passwordEncoder.matches("old-pass", PASSWORD_HASH)).thenReturn(true);
        when(passwordEncoder.matches("NewStrongPassword#2", PASSWORD_HASH)).thenReturn(false);
        when(passwordEncoder.encode("NewStrongPassword#2")).thenReturn("new-hash-2");
        when(sessionService.revokeAllForUser(activeUser.getId(), null, SessionService.REASON_PASSWORD_CHANGED))
                .thenReturn(1);

        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "none")
                .subject(EMAIL)
                .claim("email", EMAIL)
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
        try {
            Object result = authService.changePassword("old-pass", "NewStrongPassword#2", "1.2.3.4", "ua");

            assertThat(result).isEqualTo(java.util.Map.of("message", "Password changed successfully"));
            verify(usersRepository).save(org.mockito.ArgumentMatchers.argThat(user -> user != null
                    && !Boolean.TRUE.equals(user.getForcePasswordChange())
                    && "new-hash-2".equals(user.getPasswordHash())
                    && user.getPasswordChangedAt() != null));
            verify(sessionService).revokeAllForUser(activeUser.getId(), null, SessionService.REASON_PASSWORD_CHANGED);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private Object requestOtpWith2faEnabled() {
        when(usersRepository.findByEmail(EMAIL)).thenReturn(Optional.of(activeUser));
        when(passwordEncoder.matches(PASSWORD, PASSWORD_HASH)).thenReturn(true);
        return authService.requestOtp(EMAIL, PASSWORD, "1.2.3.4", "ua");
    }

    private users argThatLockedUntilIsSet() {
        return org.mockito.ArgumentMatchers.argThat(u -> u != null && u.getLockedUntil() != null);
    }

    // ── Immediate mid-session lockout: /auth/validate must consult the live users row so a
    // suspended/deactivated account is blocked on its very next request, not at refresh time. ──

    private void stubTokenClaimsFor(UUID userId) {
        when(jwtUtils.getEmailFromJwtToken("token")).thenReturn(EMAIL);
        when(jwtUtils.getUsernameFromJwtToken("token")).thenReturn("user1");
        when(jwtUtils.getUserIdFromJwtToken("token")).thenReturn(userId);
    }

    @Test
    void validateJwtTokenRejectsSuspendedUserWithAccountErrorCode() {
        UUID userId = activeUser.getId();
        stubTokenClaimsFor(userId);
        when(usersRepository.findById(userId)).thenReturn(Optional.of(
                users.builder().id(userId).username("user1").email(EMAIL).status("SUSPENDED").build()));

        assertThatThrownBy(() -> authService.validateJwtToken("token"))
                .isInstanceOf(AccountNotActiveException.class)
                .hasMessageContaining("suspended")
                .extracting(e -> ((AccountNotActiveException) e).getErrorCode())
                .isEqualTo(AccountNotActiveException.ERROR_SUSPENDED);
    }

    @Test
    void validateJwtTokenRejectsDeactivatedUserWithAccountErrorCode() {
        UUID userId = activeUser.getId();
        stubTokenClaimsFor(userId);
        when(usersRepository.findById(userId)).thenReturn(Optional.of(
                users.builder().id(userId).username("user1").email(EMAIL).status("INACTIVE").build()));

        assertThatThrownBy(() -> authService.validateJwtToken("token"))
                .isInstanceOf(AccountNotActiveException.class)
                .extracting(e -> ((AccountNotActiveException) e).getErrorCode())
                .isEqualTo(AccountNotActiveException.ERROR_DEACTIVATED);
    }

    @Test
    void validateJwtTokenRejectsDeletedUser() {
        UUID userId = activeUser.getId();
        stubTokenClaimsFor(userId);
        when(usersRepository.findById(userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.validateJwtToken("token"))
                .isInstanceOf(AccountNotActiveException.class)
                .extracting(e -> ((AccountNotActiveException) e).getErrorCode())
                .isEqualTo(AccountNotActiveException.ERROR_NOT_ACTIVE);
    }

    @Test
    void validateJwtTokenStillServesActiveUser() {
        UUID userId = activeUser.getId();
        stubTokenClaimsFor(userId);
        when(usersRepository.findById(userId)).thenReturn(Optional.of(activeUser));

        Map<?, ?> result = authService.validateJwtToken("token");

        assertThat(result.get("userId")).isEqualTo(userId.toString());
        assertThat(result.get("username")).isEqualTo("user1");
    }
}
