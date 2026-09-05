package com.nilechainlabs.authentication.controller;

import com.nilechainlabs.authentication.dto.RoleRequest;
import com.nilechainlabs.authentication.dto.UserRequest;
import com.nilechainlabs.authentication.dto.UserResponse;
import com.nilechainlabs.authentication.dto.PublicSignupRequest;
import com.nilechainlabs.authentication.dto.PublicSignupResponse;
import com.nilechainlabs.authentication.model.*;
import com.nilechainlabs.authentication.service.*;
import com.nilechainlabs.authentication.exception.AccountNotActiveException;
import com.nilechainlabs.authentication.exception.ErrorResponse;
import com.nilechainlabs.authentication.security.RequestContext;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.time.Instant;
import jakarta.validation.Valid;
import org.slf4j.MDC;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Home Cell's Identity/Authentication surface: authentication (login/OTP/refresh/logout),
 * self-service password flows, sessions, login history, and Users/Roles/Permissions/
 * Role-Permissions/User-Roles administration. The bancassurance partner-onboarding admin panel
 * that used to share this controller (branches, insurers, agents, license classes, maker-checker
 * approvals) has been removed entirely — none of it belongs in an identity service, and Home
 * Cell never had it in its spec to begin with.
 */
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;
    private final RoleService roleService;
    private final PermissionService permissionService;
    private final RolePermissionService rolePermissionService;
    private final UserRoleService userRoleService;
    private final AuthService authService;
    private final SessionService sessionService;
    private final LoginHistoryService loginHistoryService;

    private static String clientIp(HttpServletRequest http) {
        String forwarded = http.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return http.getRemoteAddr();
    }

    private static String userAgent(HttpServletRequest http) {
        return http.getHeader("User-Agent");
    }

    // ============================
    // Authentication (public)
    // ============================

    @PostMapping("/public/signup")
    public ResponseEntity<PublicSignupResponse> publicSignup(@Valid @RequestBody PublicSignupRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(userService.publicSignup(request));
    }

    @PostMapping("/register")
    @PreAuthorize("hasAuthority('USER:CREATE')")
    public ResponseEntity<UserResponse> register(@RequestBody UserRequest request) {
        users created = userService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(userService.toEnrichedResponse(created));
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest request, HttpServletRequest http) {
        try {
            // Object: AuthService.requestOtp returns either OtpRequestResult (2FA enabled) or a
            // LoginResponse directly (2FA disabled) — see its javadoc.
            Object result = authService.requestOtp(
                    request.email(), request.password(), clientIp(http), userAgent(http));
            if (result instanceof AuthService.LoginResponse loginResponse) {
                return ResponseEntity.ok()
                        .header(HttpHeaders.SET_COOKIE, buildRefreshCookie(loginResponse.refreshToken(), http).toString())
                        .body(loginResponse);
            }
            return ResponseEntity.ok(result);
        } catch (RuntimeException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/verify-otp")
    public ResponseEntity<?> verifyOtp(@RequestBody VerifyOtpRequest request, HttpServletRequest http) {
        try {
            AuthService.LoginResponse response = authService.verifyOtp(
                    request.sessionId(), request.otp(), clientIp(http), userAgent(http));
            return ResponseEntity.ok()
                    .header(HttpHeaders.SET_COOKIE, buildRefreshCookie(response.refreshToken(), http).toString())
                    .body(response);
        } catch (RuntimeException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/refresh")
    public ResponseEntity<?> refresh(@RequestBody(required = false) RefreshRequest request, HttpServletRequest http) {
        try {
            String refreshToken = authService.resolveRefreshToken(
                    http, request != null ? request.refreshToken() : null);
            if (refreshToken == null || refreshToken.isBlank()) {
                return ResponseEntity.badRequest().body(Map.of("message", "refreshToken is required"));
            }
            AuthService.LoginResponse response = authService.refresh(
                    refreshToken, clientIp(http), userAgent(http));
            return ResponseEntity.ok()
                    .header(HttpHeaders.SET_COOKIE, buildRefreshCookie(response.refreshToken(), http).toString())
                    .body(response);
        } catch (RuntimeException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(@RequestBody(required = false) RefreshRequest request,
                                    HttpServletRequest http) {
        String refreshToken = authService.resolveRefreshToken(
                http, request != null ? request.refreshToken() : null);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, clearRefreshCookie(http).toString())
                .body(authService.logout(refreshToken, clientIp(http), userAgent(http)));
    }

    private ResponseCookie buildRefreshCookie(String refreshToken, HttpServletRequest http) {
        return ResponseCookie.from(authService.getRefreshCookieName(), refreshToken)
                .httpOnly(true)
                .secure(shouldUseSecureCookie(http))
                .sameSite(authService.getRefreshCookieSameSite())
                .path(authService.getRefreshCookiePath())
                .maxAge(authService.getRefreshExpirationSeconds())
                .build();
    }

    private ResponseCookie clearRefreshCookie(HttpServletRequest http) {
        return ResponseCookie.from(authService.getRefreshCookieName(), "")
                .httpOnly(true)
                .secure(shouldUseSecureCookie(http))
                .sameSite(authService.getRefreshCookieSameSite())
                .path(authService.getRefreshCookiePath())
                .maxAge(0)
                .build();
    }

    private boolean shouldUseSecureCookie(HttpServletRequest http) {
        if (!authService.isRefreshCookieSecure()) {
            return false;
        }
        if (http == null) {
            return false;
        }
        if (http.isSecure()) {
            return true;
        }
        String forwardedProto = http.getHeader("X-Forwarded-Proto");
        return forwardedProto != null && "https".equalsIgnoreCase(forwardedProto);
    }

    // ============================
    // My sessions & login history (self-service — always scoped to the JWT's user)
    // ============================

    @GetMapping("/sessions")
    public ResponseEntity<?> listMySessions() {
        UUID userId = RequestContext.getRequiredUserId();
        List<Map<String, Object>> sessions = sessionService.listActiveSessions(userId).stream()
                .map(s -> {
                    Map<String, Object> m = new java.util.LinkedHashMap<String, Object>();
                    m.put("id", s.getId());
                    m.put("issuedAt", s.getIssuedAt());
                    m.put("expiresAt", s.getExpiresAt());
                    m.put("lastUsedAt", s.getLastUsedAt());
                    m.put("ipAddress", s.getIpAddress());
                    m.put("userAgent", s.getUserAgent());
                    return m;
                })
                .toList();
        return ResponseEntity.ok(sessions);
    }

    @DeleteMapping("/sessions/{id}")
    public ResponseEntity<?> revokeMySession(@PathVariable UUID id, HttpServletRequest http) {
        UUID userId = RequestContext.getRequiredUserId();
        try {
            sessionService.revokeSession(id, userId);
            loginHistoryService.record(userId, RequestContext.getEmail(),
                    login_history.SESSION_REVOKED, "Session " + id, clientIp(http), userAgent(http));
            return ResponseEntity.ok(Map.of("message", "Session revoked"));
        } catch (RuntimeException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/sessions/revoke-others")
    public ResponseEntity<?> revokeOtherSessions(@RequestBody(required = false) RevokeOthersRequest request,
                                                 HttpServletRequest http) {
        UUID userId = RequestContext.getRequiredUserId();
        UUID keep = request != null ? request.keepSessionId() : null;
        int revoked = sessionService.revokeAllForUser(userId, keep, SessionService.REASON_USER_REVOKED);
        loginHistoryService.record(userId, RequestContext.getEmail(),
                login_history.SESSION_REVOKED, revoked + " other session(s)", clientIp(http), userAgent(http));
        return ResponseEntity.ok(Map.of("message", "Other sessions revoked", "revokedCount", revoked));
    }

    @GetMapping("/login-history")
    public ResponseEntity<?> myLoginHistory(@RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "20") int size) {
        UUID userId = RequestContext.getRequiredUserId();
        return ResponseEntity.ok(loginHistoryService.historyForUser(userId, page, size));
    }

    @GetMapping("/users/{id}/login-history")
    @PreAuthorize("hasAuthority('USER:VIEW')")
    public ResponseEntity<?> userLoginHistory(@PathVariable UUID id,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(loginHistoryService.historyForUser(id, page, size));
    }

    @PostMapping("/resend-otp")
    public ResponseEntity<?> resendOtp(@RequestBody ResendOtpRequest request) {
        try {
            String message = authService.resendOtp(request.sessionId());
            return ResponseEntity.ok(new ResendOtpResponse(message));
        } catch (RuntimeException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/validate")
    public ResponseEntity<?> validateToken(@RequestBody Map<String, String> body, HttpServletRequest request) {
        try {
            String token = body.get("token");
            if (token == null || token.isBlank()) {
                return ResponseEntity.badRequest().body(Map.of("message", "token is required"));
            }
            Map<?,?> result = authService.validateJwtToken(token);
            Object userId = result.get("userId");
            if (userId != null) {
                MDC.put("userId", String.valueOf(userId));
                request.setAttribute("userId", String.valueOf(userId));
            }
            return ResponseEntity.ok(result);
        } catch (AccountNotActiveException e) {
            // Structured 403 (not the plain-string 401 below): the gateway forwards this body
            // verbatim so the SPA can raise its blocking "account suspended/deactivated" dialog
            // instead of running the generic session-expired flow.
            return ResponseEntity.status(e.getHttpStatus()).body(ErrorResponse.builder()
                    .status(e.getHttpStatus().value())
                    .error(HttpStatus.FORBIDDEN.getReasonPhrase())
                    .message(e.getMessage())
                    .errorCode(e.getErrorCode())
                    .correlationId(MDC.get("correlationId"))
                    .timestamp(Instant.now())
                    .path(request.getRequestURI())
                    .details(Map.of("accountStatus", e.getAccountStatus() == null ? "UNKNOWN" : e.getAccountStatus()))
                    .build());
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Invalid or expired token: " + e.getMessage());
        }
    }

    @PostMapping("/send-forgot-password-code")
    public ResponseEntity<?> sendForgotPasswordCode(@RequestBody forgotPasswordRequest request) {
        try {
            if (request == null || request.email() == null || request.email().isBlank()) {
                return ResponseEntity.badRequest().body(Map.of("message", "email is required"));
            }
            return ResponseEntity.ok(authService.sendForgotPasswordCode(request.email().trim()));
        } catch (RuntimeException e) {
            // Do not leak whether the email exists — always answer as if a code was sent.
            return ResponseEntity.ok(Map.of("message", "If that email is registered, a reset code has been sent"));
        }
    }

    @PostMapping("/verify-forgot-password-code")
    public ResponseEntity<?> verifyForgotPasswordCode(@RequestBody verifyForgotPasswordCodeRequest request) {
        try {
            return ResponseEntity.ok(authService.verifyForgotPasswordCode(request.email(),request.code()));
        } catch (RuntimeException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/reset-password")
    public ResponseEntity<?> resetPassword(@RequestBody resetPasswordRequest request, HttpServletRequest http) {
        try {
            return ResponseEntity.ok(authService.resetPassword(
                    request.email(), request.password(), clientIp(http), userAgent(http)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (RuntimeException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/change-password")
    public ResponseEntity<?> changePassword(@RequestBody changePasswordRequest request, HttpServletRequest http) {
        try {
            return ResponseEntity.ok(authService.changePassword(
                    request.oldPassword(), request.newPassword(), clientIp(http), userAgent(http)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (RuntimeException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", e.getMessage()));
        }
    }

    record LoginRequest(String email, String password) {}
    record VerifyOtpRequest(String sessionId, String otp) {}
    record ResendOtpRequest(String sessionId) {}
    record ResendOtpResponse(String message) {}
    record RefreshRequest(String refreshToken) {}
    record RevokeOthersRequest(UUID keepSessionId) {}
    record forgotPasswordRequest(String email) {}
    record verifyForgotPasswordCodeRequest(String email, String code) {}
    record resetPasswordRequest(String email, String password) {}
    record changePasswordRequest(String oldPassword, String newPassword) {}

    // ============================
    // Users
    // ============================

    @PostMapping("/users")
    @PreAuthorize("hasAuthority('USER:CREATE')")
    public ResponseEntity<?> createUser(@RequestBody UserRequest request) {
        try {
            if (request.getCreatedBy() == null) {
                UUID userId = RequestContext.getUserId();
                request.setCreatedBy(userId);
            }
            users created = userService.create(request);
            return ResponseEntity.status(HttpStatus.CREATED).body(userService.toEnrichedResponse(created));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (RuntimeException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", e.getMessage()));
        }
    }

    @GetMapping("/users")
    @PreAuthorize("hasAuthority('USER:VIEW')")
    public ResponseEntity<List<UserResponse>> getAllUsers() {
        return ResponseEntity.ok(userService.findAllEnriched());
    }

    /** Bulk-create (2.11): validates the whole CSV batch before creating anything — see
     *  {@link com.nilechainlabs.authentication.service.UserService#bulkImport} for the all-or-nothing contract. */
    @PostMapping("/users/import")
    @PreAuthorize("hasAuthority('USER:CREATE')")
    public ResponseEntity<com.nilechainlabs.authentication.dto.UserImportResult> importUsers(
            @RequestBody List<com.nilechainlabs.authentication.dto.UserImportRow> rows) {
        com.nilechainlabs.authentication.dto.UserImportResult result =
                userService.bulkImport(rows, RequestContext.getUserId());
        return ResponseEntity.status(result.isSuccess() ? HttpStatus.CREATED : HttpStatus.BAD_REQUEST).body(result);
    }

    @GetMapping("/users/search")
    @PreAuthorize("hasAuthority('USER:VIEW')")
    public ResponseEntity<Map<String, Object>> searchUsers(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(userService.searchEnriched(query, status, page, size));
    }

    /**
     * Same as /users/search, plus an optional eligibility filter — e.g. {@code permission=
     * MEMBERSHIP:APPROVE} returns only users whose role(s) actually grant that authority. Backs
     * "who is eligible to perform this action" pickers so callers reuse the real role/permission
     * model instead of listing every user or hardcoding a list.
     */
    @GetMapping("/users/search/eligible")
    @PreAuthorize("hasAuthority('USER:VIEW')")
    public ResponseEntity<Map<String, Object>> searchEligibleUsers(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String status,
            @RequestParam String permission,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(userService.searchEnriched(query, status, permission, page, size));
    }

    @GetMapping("/users/stats")
    @PreAuthorize("hasAuthority('USER:VIEW')")
    public ResponseEntity<Map<String, Long>> getUserStatusStats() {
        return ResponseEntity.ok(userService.getStatusCounts());
    }

    @PostMapping("/users/{id}/status")
    @PreAuthorize("hasAnyAuthority('USER:UPDATE', 'USER:DEACTIVATE', 'USER:MANAGE')")
    public ResponseEntity<?> changeUserStatus(@PathVariable UUID id, @RequestBody ChangeStatusRequest request,
                                              HttpServletRequest http) {
        try {
            UserResponse updated = userService.changeStatus(id, request.status(), request.reason(),
                    RequestContext.getUserId(), clientIp(http), userAgent(http));
            return ResponseEntity.ok(updated);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (org.springframework.security.access.AccessDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (RuntimeException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", e.getMessage()));
        }
    }

    record ChangeStatusRequest(String status, String reason) {}

    @GetMapping("/users/{id}")
    @PreAuthorize("hasAuthority('USER:VIEW')")
    public ResponseEntity<UserResponse> getUserById(@PathVariable UUID id) {
        return userService.findById(id)
                .map(u -> ResponseEntity.ok(userService.toEnrichedResponse(u)))
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/users/username/{username}")
    @PreAuthorize("hasAuthority('USER:VIEW')")
    public ResponseEntity<UserResponse> getUserByUsername(@PathVariable String username) {
        return userService.findByUsername(username)
                .map(u -> ResponseEntity.ok(userService.toEnrichedResponse(u)))
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/users/email/{email}")
    @PreAuthorize("hasAuthority('USER:VIEW')")
    public ResponseEntity<UserResponse> getUserByEmail(@PathVariable String email) {
        return userService.findByEmail(email)
                .map(u -> ResponseEntity.ok(userService.toEnrichedResponse(u)))
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/users/{id}")
    @PreAuthorize("hasAuthority('USER:UPDATE')")
    public ResponseEntity<?> updateUser(@PathVariable UUID id, @RequestBody UserRequest request) {
        try {
            users updated = userService.update(id, request);
            return ResponseEntity.ok(userService.toEnrichedResponse(updated));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (RuntimeException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", e.getMessage()));
        }
    }

    /**
     * A real, audited deactivation rather than an unconditional hard delete: reuses
     * {@link UserService#changeStatus} (the same call {@code POST /users/{id}/status} makes), so
     * session revocation, a {@code login_history} entry, and a {@code UserStatusChangedEvent} all
     * happen for free, and the transition is reversible by reactivating the account.
     */
    @DeleteMapping("/users/{id}")
    @PreAuthorize("hasAuthority('USER:DEACTIVATE')")
    public ResponseEntity<?> deleteUser(@PathVariable UUID id, HttpServletRequest http) {
        try {
            userService.changeStatus(id, "INACTIVE", "Deactivated via DELETE /users/{id}",
                    RequestContext.getUserId(), clientIp(http), userAgent(http));
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (org.springframework.security.access.AccessDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (RuntimeException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", e.getMessage()));
        }
    }


    @GetMapping("/users/{id}/effective-permissions")
    @PreAuthorize("hasAuthority('USER:VIEW')")
    public ResponseEntity<Map<String, Object>> getEffectivePermissions(@PathVariable UUID id) {
        return ResponseEntity.ok(userService.getEffectivePermissions(id));
    }

    // ============================
    // Roles
    // ============================

    @PostMapping("/roles")
    @PreAuthorize("hasAuthority('ROLE:CREATE')")
    public ResponseEntity<roles> createRole(@RequestBody RoleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(roleService.create(request));
    }

    @PostMapping("/roles/{id}/status")
    @PreAuthorize("hasAnyAuthority('ROLE:UPDATE', 'ROLE:MANAGE')")
    public ResponseEntity<?> changeRoleStatus(@PathVariable UUID id, @RequestBody ChangeStatusRequest request) {
        try {
            roles updated = roleService.changeStatus(id, request.status(), request.reason(),
                    RequestContext.getUserId());
            return ResponseEntity.ok(updated);
        } catch (org.springframework.security.access.AccessDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (RuntimeException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/roles/{id}/clone")
    @PreAuthorize("hasAuthority('ROLE:CREATE')")
    public ResponseEntity<?> cloneRole(@PathVariable UUID id, @RequestBody CloneRoleRequest request) {
        try {
            roles cloned = roleService.clone(id, request.roleName(), RequestContext.getUserId());
            return ResponseEntity.status(HttpStatus.CREATED).body(cloned);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    record CloneRoleRequest(String roleName) {}

    @GetMapping("/roles")
    @PreAuthorize("hasAuthority('ROLE:VIEW')")
    public ResponseEntity<List<roles>> getAllRoles() {
        return ResponseEntity.ok(roleService.findAll());
    }

    @GetMapping("/roles/{id}")
    @PreAuthorize("hasAuthority('ROLE:VIEW')")
    public ResponseEntity<roles> getRoleById(@PathVariable UUID id) {
        return roleService.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/roles/name/{roleName}")
    @PreAuthorize("hasAuthority('ROLE:VIEW')")
    public ResponseEntity<roles> getRoleByName(@PathVariable String roleName) {
        return roleService.findByRoleName(roleName)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/roles/{id}")
    @PreAuthorize("hasAuthority('ROLE:UPDATE')")
    public ResponseEntity<roles> updateRole(@PathVariable UUID id, @RequestBody RoleRequest request) {
        return ResponseEntity.ok(roleService.update(id, request));
    }

    @DeleteMapping("/roles/{id}")
    @PreAuthorize("hasAuthority('ROLE:MANAGE')")
    public ResponseEntity<Void> deleteRole(@PathVariable UUID id) {
        roleService.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    // ============================
    // Permissions
    // ============================

    @PostMapping("/permissions")
    @PreAuthorize("hasAuthority('PERMISSION:MANAGE')")
    public ResponseEntity<permissions> createPermission(@RequestBody permissions entity) {
        return ResponseEntity.status(HttpStatus.CREATED).body(permissionService.create(entity));
    }

    @GetMapping("/permissions")
    @PreAuthorize("hasAuthority('PERMISSION:VIEW')")
    public ResponseEntity<List<permissions>> getAllPermissions() {
        return ResponseEntity.ok(permissionService.findAll());
    }

    @GetMapping("/permissions/{id}")
    @PreAuthorize("hasAuthority('PERMISSION:VIEW')")
    public ResponseEntity<permissions> getPermissionById(@PathVariable UUID id) {
        return permissionService.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/permissions/{id}")
    @PreAuthorize("hasAuthority('PERMISSION:MANAGE')")
    public ResponseEntity<permissions> updatePermission(@PathVariable UUID id, @RequestBody permissions entity) {
        return ResponseEntity.ok(permissionService.update(id, entity));
    }

    @DeleteMapping("/permissions/{id}")
    @PreAuthorize("hasAuthority('PERMISSION:MANAGE')")
    public ResponseEntity<Void> deletePermission(@PathVariable UUID id) {
        permissionService.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    // ============================
    // Role Permissions
    // ============================

    @PostMapping("/role-permissions")
    @PreAuthorize("hasAuthority('ROLE:MANAGE')")
    public ResponseEntity<role_permissions> createRolePermission(@RequestBody role_permissions entity) {
        return ResponseEntity.status(HttpStatus.CREATED).body(rolePermissionService.create(entity));
    }

    @GetMapping("/role-permissions")
    @PreAuthorize("hasAuthority('ROLE:VIEW')")
    public ResponseEntity<List<role_permissions>> getAllRolePermissions() {
        return ResponseEntity.ok(rolePermissionService.findAll());
    }

    @GetMapping("/role-permissions/role/{roleId}")
    @PreAuthorize("hasAuthority('ROLE:VIEW')")
    public ResponseEntity<List<role_permissions>> getRolePermissionsByRole(@PathVariable UUID roleId) {
        return ResponseEntity.ok(rolePermissionService.findByRoleId(roleId));
    }

    @GetMapping("/role-permissions/permission/{permissionId}")
    @PreAuthorize("hasAuthority('ROLE:VIEW')")
    public ResponseEntity<List<role_permissions>> getRolePermissionsByPermission(@PathVariable UUID permissionId) {
        return ResponseEntity.ok(rolePermissionService.findByPermissionId(permissionId));
    }

    @DeleteMapping("/role-permissions/{id}")
    @PreAuthorize("hasAuthority('ROLE:MANAGE')")
    public ResponseEntity<Void> deleteRolePermission(@PathVariable UUID id) {
        rolePermissionService.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    // ============================
    // User Roles
    // ============================

    @PostMapping("/user-roles")
    @PreAuthorize("hasAuthority('ROLE:ASSIGN')")
    public ResponseEntity<user_roles> createUserRole(@RequestBody user_roles entity) {
        return ResponseEntity.status(HttpStatus.CREATED).body(userRoleService.create(entity));
    }

    @GetMapping("/user-roles")
    @PreAuthorize("hasAuthority('USER:VIEW')")
    public ResponseEntity<List<user_roles>> getAllUserRoles() {
        return ResponseEntity.ok(userRoleService.findAll());
    }

    @GetMapping("/user-roles/user/{userId}")
    @PreAuthorize("hasAuthority('USER:VIEW')")
    public ResponseEntity<List<user_roles>> getUserRolesByUser(@PathVariable UUID userId) {
        return ResponseEntity.ok(userRoleService.findByUserId(userId));
    }

    @GetMapping("/user-roles/role/{roleId}")
    @PreAuthorize("hasAuthority('USER:VIEW')")
    public ResponseEntity<List<user_roles>> getUserRolesByRole(@PathVariable UUID roleId) {
        return ResponseEntity.ok(userRoleService.findByRoleId(roleId));
    }

    @DeleteMapping("/user-roles/{id}")
    @PreAuthorize("hasAuthority('ROLE:ASSIGN')")
    public ResponseEntity<Void> deleteUserRole(@PathVariable UUID id) {
        userRoleService.deleteById(id);
        return ResponseEntity.noContent().build();
    }
}
