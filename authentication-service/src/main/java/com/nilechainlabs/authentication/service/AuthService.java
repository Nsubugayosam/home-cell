package com.nilechainlabs.authentication.service;

import com.nilechainlabs.authentication.events.AccountLockedEvent;
import com.nilechainlabs.authentication.events.PasswordChangedEvent;
import com.nilechainlabs.authentication.events.UserLoggedInEvent;
import com.nilechainlabs.authentication.events.NotificationRequestedEvent;
import com.nilechainlabs.authentication.events.RecipientInfo;
import com.nilechainlabs.authentication.exception.AccountNotActiveException;
import com.nilechainlabs.authentication.kafka.EventPublisher;
import com.nilechainlabs.authentication.kafka.KafkaTopicConstants;
import com.nilechainlabs.authentication.security.SchedulerLockExempt;
import com.nilechainlabs.authentication.security.RequestContext;
import com.nilechainlabs.authentication.config.JwtUtils;
import com.nilechainlabs.authentication.model.login_history;
import com.nilechainlabs.authentication.model.role_permissions;
import com.nilechainlabs.authentication.model.roles;
import com.nilechainlabs.authentication.model.user_roles;
import com.nilechainlabs.authentication.model.users;
import com.nilechainlabs.authentication.repository.roles_repository;
import com.nilechainlabs.authentication.repository.users_repository;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {
    private static final SecureRandom RNG = new SecureRandom();

    private final users_repository usersRepository;
    private final roles_repository rolesRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserRoleService userRoleService;
    private final RolePermissionService rolePermissionService;
    private final PermissionService permissionService;
    private final JwtUtils jwtUtils;
    private final EventPublisher eventPublisher;
    private final SessionService sessionService;
    private final LoginHistoryService loginHistoryService;
    private final PasswordPolicyService passwordPolicyService;

    @Value("${app.otp.expiry-seconds:300}")
    private long otpExpirySeconds;

    @Value("${app.security.max-failed-attempts:5}")
    private int maxFailedAttempts;

    @Value("${app.security.failed-attempt-window-minutes:15}")
    private int failedAttemptWindowMinutes;

    @Value("${app.security.lock-duration-minutes:15}")
    private int lockDurationMinutes;

    @Value("${app.security.enable-2fa:true}")
    private boolean enable2faAuth;

    @Value("${app.jwt.refresh-expiration-ms:604800000}")
    private long refreshExpirationMs;

    @Value("${app.auth.refresh-cookie.name:refresh_token}")
    private String refreshCookieName;

    @Value("${app.auth.refresh-cookie.path:/api/v1/auth}")
    private String refreshCookiePath;

    @Value("${app.auth.refresh-cookie.same-site:Lax}")
    private String refreshCookieSameSite;

    @Value("${app.auth.refresh-cookie.secure:true}")
    private boolean refreshCookieSecure;

    private final Map<String, OtpSession> otpStore = new ConcurrentHashMap<>();
    private final Map<String, ForgotPasswordSession> forgotPasswordStore = new ConcurrentHashMap<>();

    private Duration failedAttemptWindow() {
        return Duration.ofMinutes(failedAttemptWindowMinutes);
    }

    private Duration lockDuration() {
        return Duration.ofMinutes(lockDurationMinutes);
    }

    /**
     * Returns either an {@link OtpRequestResult} (2FA enabled — the existing flow, caller must
     * still call {@code /verify-otp}) or a {@link LoginResponse} (2FA disabled — the JWT is issued
     * immediately, same as a completed {@link #verifyOtp}). {@code AuthController.login} already
     * returns {@code ResponseEntity<?>}, so both shapes pass through unchanged.
     */
    // The failed-attempt lockout path below does two writes (lockedUntil + login_history) that
    // must land together, and the 2FA-disabled branch falls through to completeLogin's own writes
    // (session issuance + login_history) — both need one transaction, not one per repository call.
    @Transactional
    public Object requestOtp(String email, String password, String ipAddress, String userAgent) {
        users user = usersRepository.findByEmail(email)
                .orElseThrow(() -> {
                    loginHistoryService.record(null, email, login_history.LOGIN_FAILED,
                            "Unknown email", ipAddress, userAgent);
                    return new RuntimeException("Invalid email or password");
                });

        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(LocalDateTime.now())) {
            throw new RuntimeException("Account is temporarily locked due to repeated failed logins. "
                    + "Try again later or reset your password.");
        }

        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            loginHistoryService.record(user.getId(), email, login_history.LOGIN_FAILED,
                    "Wrong password", ipAddress, userAgent);
            long recentFailures = loginHistoryService.recentFailedAttempts(
                    email, LocalDateTime.now().minus(failedAttemptWindow()));
            if (recentFailures >= maxFailedAttempts) {
                user.setLockedUntil(LocalDateTime.now().plus(lockDuration()));
                usersRepository.save(user);
                loginHistoryService.record(user.getId(), email, login_history.ACCOUNT_LOCKED,
                        recentFailures + " failed attempts", ipAddress, userAgent);
                log.warn("Account locked for {} after {} failed attempts", email, recentFailures);
                // Workflow-consumable security signal (EVENT nodes can react to it).
                eventPublisher.publish(KafkaTopicConstants.AUTHENTICATION_EVENTS,
                        user.getId().toString(),
                        AccountLockedEvent.builder()
                                .userId(user.getId())
                                .email(email)
                                .failedAttempts(recentFailures)
                                .lockedUntil(user.getLockedUntil().atZone(java.time.ZoneOffset.UTC).toInstant())
                                .ipAddress(ipAddress)
                                .lockedAt(Instant.now())
                                .build());
                throw new RuntimeException("Account locked after too many failed attempts. "
                        + "Try again in " + lockDuration().toMinutes() + " minutes or reset your password.");
            }
            throw new RuntimeException("Invalid email or password");
        }

        if (!"ACTIVE".equals(user.getStatus())) {
            throw new RuntimeException("Account is not active. Status: " + user.getStatus());
        }

        if (!enable2faAuth) {
            log.info("2FA disabled by app.security.enable-2fa — issuing tokens for {} without OTP", email);
            return completeLogin(user.getId(), user.getUsername(), user.getEmail(), ipAddress, userAgent);
        }

        String sessionId = UUID.randomUUID().toString();
        String otp = String.format("%06d", RNG.nextInt(1000000));
        otpStore.put(sessionId, new OtpSession(otp, Instant.now().plusSeconds(otpExpirySeconds),
                user.getId(), user.getUsername(), user.getEmail()));

        log.info("Generated OTP for user [{}]", email);

        // Publish to Kafka — fire-and-forget. Login no longer fails if notification-service is down.
        // notification-service consumes church.notification.events and dispatches the email with retry.
        publishOtpEvent(user.getId(), user.getUsername(), email, otp, "OtpSentEvent");

        return new OtpRequestResult("OTP sent to registered email", sessionId, otpExpirySeconds);
    }

    // completeLogin below does session issuance + login_history together; same reasoning as requestOtp.
    @Transactional
    public LoginResponse verifyOtp(String sessionId, String otp, String ipAddress, String userAgent) {
        OtpSession session = otpStore.remove(sessionId);
        if (session == null) {
            throw new RuntimeException("No OTP requested. Please login first.");
        }
        if (Instant.now().isAfter(session.expiry())) {
            throw new RuntimeException("OTP has expired. Please login again.");
        }
        if (!session.otp().equals(otp)) {
            otpStore.put(sessionId, session);
            loginHistoryService.record(session.userId(), session.email(), login_history.OTP_FAILED,
                    "Wrong OTP", ipAddress, userAgent);
            throw new RuntimeException("Invalid OTP.");
        }

        return completeLogin(session.userId(), session.username(), session.email(), ipAddress, userAgent);
    }

    /** Shared tail of a successful authentication (OTP-verified, or 2FA disabled entirely): builds
     *  authorities, issues the JWT + refresh session, records history, publishes the login event. */
    private LoginResponse completeLogin(UUID userId, String username, String email, String ipAddress, String userAgent) {
        List<String> roleNames = buildRoleNames(userId);
        List<String> authorities = buildAuthorities(userId);
        boolean forcePasswordChange = usersRepository.findById(userId)
                .map(u -> Boolean.TRUE.equals(u.getForcePasswordChange()))
                .orElse(false);
        String token = jwtUtils.generateToken(email, userId, username, authorities, roleNames);

        SessionService.IssuedSession issued =
                sessionService.issue(userId, ipAddress, userAgent);
        loginHistoryService.record(userId, email, login_history.LOGIN_SUCCESS,
                null, ipAddress, userAgent);

        // Workflow-consumable login signal (welcome sequences, new-device alerts, …).
        eventPublisher.publish(KafkaTopicConstants.AUTHENTICATION_EVENTS,
                userId.toString(),
                UserLoggedInEvent.builder()
                        .userId(userId)
                        .username(username)
                        .email(email)
                        .ipAddress(ipAddress)
                        .userAgent(userAgent)
                        .authSessionId(issued.sessionId())
                        .loggedInAt(Instant.now())
                        .build());

        return new LoginResponse(token, userId, username,
                email, authorities,
                issued.rawRefreshToken(), issued.sessionId(), jwtUtils.getJwtExpirationMs(),
                forcePasswordChange);
    }

    /**
     * Rotate a refresh token into a fresh access token + fresh refresh token.
     * Authorities are rebuilt from the database on every refresh, so role and
     * permission changes take effect within one access-token lifetime.
     */
    // sessionService.rotate() and the inactive-account revokeAllForUser() below must both commit
    // or both roll back together with this method's own reads/writes.
    @Transactional
    public LoginResponse refresh(String refreshToken, String ipAddress, String userAgent) {
        SessionService.RotationResult rotated = sessionService.rotate(refreshToken, ipAddress, userAgent);

        users user = usersRepository.findById(rotated.userId())
                .orElseThrow(() -> new RuntimeException("User no longer exists"));
        if (!"ACTIVE".equals(user.getStatus())) {
            sessionService.revokeAllForUser(user.getId(), null, SessionService.REASON_USER_REVOKED);
            throw new RuntimeException("Account is not active. Status: " + user.getStatus());
        }

        List<String> roleNames = buildRoleNames(user.getId());
        List<String> authorities = buildAuthorities(user.getId());
        String token = jwtUtils.generateToken(user.getEmail(), user.getId(), user.getUsername(),
                authorities, roleNames);

        return new LoginResponse(token, user.getId(), user.getUsername(),
                user.getEmail(), authorities,
                rotated.rawRefreshToken(), rotated.sessionId(), jwtUtils.getJwtExpirationMs(),
                Boolean.TRUE.equals(user.getForcePasswordChange()));
    }

    public String resolveRefreshToken(HttpServletRequest request, String refreshTokenFromBody) {
        if (refreshTokenFromBody != null && !refreshTokenFromBody.isBlank()) {
            return refreshTokenFromBody;
        }
        if (request == null || request.getCookies() == null) {
            return null;
        }
        for (Cookie cookie : request.getCookies()) {
            if (refreshCookieName.equals(cookie.getName())
                    && cookie.getValue() != null
                    && !cookie.getValue().isBlank()) {
                return cookie.getValue();
            }
        }
        return null;
    }

    public String getRefreshCookieName() {
        return refreshCookieName;
    }

    public String getRefreshCookiePath() {
        return refreshCookiePath;
    }

    public String getRefreshCookieSameSite() {
        return refreshCookieSameSite;
    }

    public boolean isRefreshCookieSecure() {
        return refreshCookieSecure;
    }

    public long getRefreshExpirationSeconds() {
        return Math.max(0L, refreshExpirationMs / 1000L);
    }

    /** Revoke the presented refresh token. Safe to call with an expired/unknown token. */
    @Transactional
    public Object logout(String refreshToken, String ipAddress, String userAgent) {
        if (refreshToken != null && !refreshToken.isBlank()) {
            UUID userId = sessionService.revokeByRawToken(refreshToken, SessionService.REASON_LOGOUT);
            if (userId != null) {
                loginHistoryService.record(userId, null, login_history.LOGOUT, null, ipAddress, userAgent);
            }
        }
        return Map.of("message", "Logged out");
    }

    public String resendOtp(String sessionId) {
        OtpSession session = otpStore.get(sessionId);
        if (session == null) {
            throw new RuntimeException("No OTP session found. Please login again.");
        }
        if (Instant.now().isAfter(session.expiry())) {
            otpStore.remove(sessionId);
            throw new RuntimeException("OTP session has expired. Please login again.");
        }

        String newOtp = String.format("%06d", RNG.nextInt(1000000));
        otpStore.put(sessionId, new OtpSession(newOtp, Instant.now().plusSeconds(otpExpirySeconds),
                session.userId(), session.username(), session.email()));

        log.info("Resent OTP for user [{}]", session.email());

        publishOtpEvent(session.userId(), session.username(), session.email(), newOtp, "OtpSentEvent");

        return "OTP resent successfully";
    }

    private void publishOtpEvent(UUID userId, String username, String email, String code, String type) {
        eventPublisher.publish(
                KafkaTopicConstants.NOTIFICATION_EVENTS,
                userId.toString(),
                NotificationRequestedEvent.builder()
                        .notificationType(type)
                        .recipients(List.of(RecipientInfo.builder()
                                .userId(userId.toString())
                                .name(username)
                                .email(email)
                                .role("user")
                                .build()))
                        .templateVariables(Map.of(
                                "recipientName", username,
                                "recipientEmail", email,
                                "otpCode", code,
                                "expiryMinutes", String.valueOf(otpExpirySeconds / 60)
                        ))
                        .channels(List.of("EMAIL"))
                        .priority("HIGH")
                        .build()
        );
    }

    private List<String> buildAuthorities(UUID userId) {
        List<String> authorities = new ArrayList<>();
        List<user_roles> userRoles = userRoleService.findByUserId(userId);
        for (user_roles ur : userRoles) {
            List<role_permissions> rolePerms = rolePermissionService.findByRoleId(ur.getRoleId());
            for (role_permissions rp : rolePerms) {
                permissionService.findById(rp.getPermissionId())
                        .ifPresent(perm -> authorities.add(perm.getResource() + ":" + perm.getAction()));
            }
        }
        return authorities;
    }

    private List<String> buildRoleNames(UUID userId) {
        LinkedHashSet<String> roleNames = new LinkedHashSet<>();
        for (user_roles userRole : userRoleService.findByUserId(userId)) {
            rolesRepository.findById(userRole.getRoleId())
                    .map(roles::getRoleName)
                    .ifPresent(roleNames::add);
        }
        return new ArrayList<>(roleNames);
    }

    // otpStore/forgotPasswordStore (below) are per-instance in-memory maps, not DB rows — a
    // distributed lock here would leave N-1 of N replicas' own local maps growing unbounded, since
    // each replica only ever holds the sessions it itself issued. Same shape as api-gateway's
    // SseTicketStore.evictExpired().
    @Scheduled(fixedRate = 60000)
    @SchedulerLockExempt(reason = "per-instance in-memory OTP/forgot-password session maps — each "
            + "replica must evict only the sessions it itself issued; locking would leave other "
            + "replicas' expired sessions to grow unbounded")
    public void cleanExpiredOtps() {
        Instant now = Instant.now();
        otpStore.values().removeIf(session -> now.isAfter(session.expiry()));
        forgotPasswordStore.values().removeIf(session -> now.isAfter(session.expiry()));
    }

    private record OtpSession(String otp, Instant expiry, UUID userId,
                              String username, String email) {}
    private record ForgotPasswordSession(String code, Instant expiry, UUID userId,
                                         String username, String email, boolean verified) {}
    public record OtpRequestResult(String message, String sessionId, long expiresInSeconds) {}
    public record LoginResponse(String token, UUID userId, String username,
                                String email, List<String> authorities,
                                String refreshToken, UUID authSessionId, long expiresInMs,
                                boolean forcePasswordChange) {}

    public Map<?,?> validateJwtToken(String token) {
        String email = jwtUtils.getEmailFromJwtToken(token);
        String username = jwtUtils.getUsernameFromJwtToken(token);
        UUID userId = jwtUtils.getUserIdFromJwtToken(token);

        // Immediate mid-session enforcement: an access JWT stays cryptographically valid until
        // it expires, so a user suspended/deactivated by an administrator would otherwise keep
        // working until the next refresh cycle. This endpoint sits on every gateway-authenticated
        // request path (AuthenticationFilter delegates here), so consulting the live row closes
        // that window. Deliberately no cache — the block must land on the very next request.
        users user = usersRepository.findById(userId).orElse(null);
        if (user == null || !"ACTIVE".equals(user.getStatus())) {
            throw new AccountNotActiveException(user == null ? "DELETED" : user.getStatus());
        }
        List<String> authorities = jwtUtils.getAuthoritiesFromJwtToken(token);
        String role = jwtUtils.getRoleFromJwtToken(token);
        List<String> roles = jwtUtils.getRolesFromJwtToken(token);

        java.util.HashMap<String, Object> result = new java.util.HashMap<>();
        result.put("email", email);
        result.put("username", username);
        result.put("userId", userId.toString());
        result.put("authorities", authorities);
        if (role != null && !role.isBlank()) {
            result.put("role", role);
        }
        result.put("roles", roles);
        return result;
    }

    public Object sendForgotPasswordCode(String email) {
        users user = usersRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("Email not found"));

        String code = String.format("%06d", RNG.nextInt(1000000));
        forgotPasswordStore.put(email, new ForgotPasswordSession(code,
                Instant.now().plusSeconds(otpExpirySeconds),
                user.getId(), user.getUsername(), user.getEmail(), false));

        log.info("Generated forgot password code for [{}]", email);

        eventPublisher.publish(
                KafkaTopicConstants.NOTIFICATION_EVENTS,
                user.getId().toString(),
                NotificationRequestedEvent.builder()
                        .notificationType("PasswordResetCodeEvent")
                        .recipients(List.of(RecipientInfo.builder()
                                .userId(user.getId().toString())
                                .name(user.getUsername())
                                .email(email)
                                .role("user")
                                .build()))
                        .templateVariables(Map.of(
                                "recipientName", user.getUsername(),
                                "recipientEmail", email,
                                "resetCode", code,
                                "expiryMinutes", String.valueOf(otpExpirySeconds / 60)
                        ))
                        .channels(List.of("EMAIL"))
                        .priority("HIGH")
                        .build()
        );

        return Map.of("message", "Reset code sent to registered email", "expiresInSeconds", otpExpirySeconds);
    }

    public Object verifyForgotPasswordCode(String email, String code) {
        ForgotPasswordSession session = forgotPasswordStore.get(email);
        if (session == null) {
            throw new RuntimeException("No reset code requested for this email");
        }
        if (Instant.now().isAfter(session.expiry())) {
            forgotPasswordStore.remove(email);
            throw new RuntimeException("Reset code has expired. Please request a new one.");
        }
        if (!session.code().equals(code)) {
            throw new RuntimeException("Invalid reset code");
        }
        // Mark verified so reset-password only works after a successful code check.
        forgotPasswordStore.put(email, new ForgotPasswordSession(session.code(), session.expiry(),
                session.userId(), session.username(), session.email(), true));
        return Map.of("message", "Code verified successfully", "email", email);
    }

    // Password write, session revocation, and login_history must land together — same reasoning
    // as UserService/SessionService's own multi-write methods.
    @Transactional
    public Object resetPassword(String email, String newPassword, String ipAddress, String userAgent) {
        ForgotPasswordSession session = forgotPasswordStore.get(email);
        if (session == null || !session.verified() || Instant.now().isAfter(session.expiry())) {
            throw new RuntimeException("Reset code not verified or expired. Please restart the reset flow.");
        }

        users user = usersRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("Email not found"));

        passwordPolicyService.validate(newPassword);
        if (passwordEncoder.matches(newPassword, user.getPasswordHash())) {
            throw new IllegalArgumentException("New password must be different from your current password");
        }

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setPasswordChangedAt(LocalDateTime.now());
        user.setForcePasswordChange(false);
        user.setLockedUntil(null); // successful reset clears any lockout
        usersRepository.save(user);

        forgotPasswordStore.remove(email);

        int revoked = sessionService.revokeAllForUser(user.getId(), null,
                SessionService.REASON_PASSWORD_CHANGED);
        loginHistoryService.record(user.getId(), email, login_history.PASSWORD_RESET,
                revoked + " session(s) revoked", ipAddress, userAgent);
        publishPasswordChangedEvent(user.getId(), email, PasswordChangedEvent.TYPE_RESET, revoked, ipAddress);

        return Map.of("message", "Password reset successfully");
    }

    @Transactional
    public Object changePassword(String oldPassword, String newPassword, String ipAddress, String userAgent) {
        String email = RequestContext.getEmail();
        if (email == null) {
            throw new RuntimeException("User not authenticated");
        }

        users user = usersRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("User not found"));

        if (!passwordEncoder.matches(oldPassword, user.getPasswordHash())) {
            throw new RuntimeException("Old password is incorrect");
        }

        passwordPolicyService.validate(newPassword);
        if (passwordEncoder.matches(newPassword, user.getPasswordHash())) {
            throw new IllegalArgumentException("New password must be different from your current password");
        }

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setPasswordChangedAt(LocalDateTime.now());
        user.setForcePasswordChange(false);
        usersRepository.save(user);

        // Standard hardening: a password change invalidates every session.
        // The client re-authenticates with the new password.
        int revoked = sessionService.revokeAllForUser(user.getId(), null,
                SessionService.REASON_PASSWORD_CHANGED);
        loginHistoryService.record(user.getId(), email, login_history.PASSWORD_CHANGED,
                revoked + " session(s) revoked", ipAddress, userAgent);
        publishPasswordChangedEvent(user.getId(), email, PasswordChangedEvent.TYPE_CHANGE, revoked, ipAddress);

        return Map.of("message", "Password changed successfully");
    }

    /** Workflow-consumable password-change signal ("your password was changed" flows, fraud correlation). */
    private void publishPasswordChangedEvent(UUID userId, String email, String changeType,
                                             int sessionsRevoked, String ipAddress) {
        eventPublisher.publish(KafkaTopicConstants.AUTHENTICATION_EVENTS,
                userId.toString(),
                PasswordChangedEvent.builder()
                        .userId(userId)
                        .email(email)
                        .changeType(changeType)
                        .sessionsRevoked(sessionsRevoked)
                        .ipAddress(ipAddress)
                        .changedAt(Instant.now())
                        .build());
    }
}
