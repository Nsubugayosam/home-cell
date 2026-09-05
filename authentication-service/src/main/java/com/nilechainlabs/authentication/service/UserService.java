package com.nilechainlabs.authentication.service;

import com.nilechainlabs.authentication.events.UserRoleAssignedEvent;
import com.nilechainlabs.authentication.events.UserRoleRevokedEvent;
import com.nilechainlabs.authentication.events.UserStatusChangedEvent;
import com.nilechainlabs.authentication.events.NotificationRequestedEvent;
import com.nilechainlabs.authentication.events.RecipientInfo;
import com.nilechainlabs.authentication.kafka.EventPublisher;
import com.nilechainlabs.authentication.kafka.KafkaTopicConstants;
import com.nilechainlabs.authentication.dao.role_permissions_dao;
import com.nilechainlabs.authentication.dao.user_roles_dao;
import com.nilechainlabs.authentication.dao.users_dao;
import com.nilechainlabs.authentication.dto.UserImportRow;
import com.nilechainlabs.authentication.dto.UserImportResult;
import com.nilechainlabs.authentication.dto.PublicSignupRequest;
import com.nilechainlabs.authentication.dto.PublicSignupResponse;
import com.nilechainlabs.authentication.dto.UserRequest;
import com.nilechainlabs.authentication.dto.UserResponse;
import com.nilechainlabs.authentication.model.login_history;
import com.nilechainlabs.authentication.model.role_permissions;
import com.nilechainlabs.authentication.model.roles;
import com.nilechainlabs.authentication.model.user_roles;
import com.nilechainlabs.authentication.repository.roles_repository;
import com.nilechainlabs.authentication.repository.users_repository;
import com.nilechainlabs.authentication.model.users;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.*;
import java.util.Locale;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {
    private final users_dao usersDao;
    private final user_roles_dao userRolesDao;
    private final RoleService roleService;
    private final PasswordEncoder passwordEncoder;
    private final roles_repository _roles_repository;
    private final users_repository usersRepository;
    private final role_permissions_dao rolePermissionsDao;
    private final PermissionService permissionService;
    private final LoginHistoryService loginHistoryService;
    private final EventPublisher eventPublisher;
    private final PasswordPolicyService passwordPolicyService;
    private final SessionService sessionService;

    /** Document 8's account states — {@code PENDING_APPROVAL}/{@code REJECTED} only ever existed
     *  for the maker-checker workflow, which Home Cell doesn't use. */
    private static final Set<String> VALID_STATUSES = Set.of(
            "ACTIVE", "SUSPENDED", "INACTIVE", "LOCKED");

    /** Plain Home Cell self-registration: email/password/name/phone → create user, assign the
     *  {@code MEMBER} role. No branch picker, no external customer record — those were
     *  bancassurance-only concepts. */
    @Transactional
    public PublicSignupResponse publicSignup(PublicSignupRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (usersRepository.existsByEmail(email)) {
            throw new IllegalArgumentException("Email address is already registered");
        }
        if (!request.password().equals(request.confirmPassword())) {
            throw new IllegalArgumentException("Password and confirmPassword must match");
        }
        passwordPolicyService.validate(request.password());

        roles memberRole = _roles_repository.findByRoleName("MEMBER")
                .orElseThrow(() -> new IllegalStateException("MEMBER role is not configured"));
        users saved = usersDao.save(users.builder()
                .username(email)
                .email(email)
                .passwordHash(passwordEncoder.encode(request.password()))
                .firstName(request.firstName().trim())
                .lastName(request.lastName().trim())
                .phoneNumber(request.mobileNumber().trim())
                .status("ACTIVE")
                .forcePasswordChange(false)
                .build());
        userRolesDao.save(user_roles.builder()
                .userId(saved.getId())
                .roleId(memberRole.getId())
                .build());
        publishUserRoleAssigned(saved, memberRole, saved.getId());
        return new PublicSignupResponse(saved.getId(), saved.getEmail(), saved.getStatus(),
                "Account created successfully");
    }

    /**
     * Pre-check (2.12) mirroring {@link #bulkImport}'s validate-before-insert pattern: without
     * this, a duplicate username/email only surfaces as a raw DB constraint violation instead of
     * a clean, field-attributable validation error.
     */
    @Transactional
    public users create(UserRequest request) {
        if (request.getUsername() != null && usersRepository.existsByUsername(request.getUsername())) {
            throw new IllegalArgumentException("Username already exists: " + request.getUsername());
        }
        if (request.getEmail() != null && usersRepository.existsByEmail(request.getEmail())) {
            throw new IllegalArgumentException("Email already exists: " + request.getEmail());
        }

        boolean isGenerated = request.getPassword() == null || request.getPassword().isBlank();
        boolean alreadyHashed = !isGenerated && request.getPassword().startsWith("$2a$");
        if (!isGenerated && !alreadyHashed) {
            passwordPolicyService.validate(request.getPassword());
        }
        String rawPassword = isGenerated ? passwordPolicyService.generateTemporaryPassword() : request.getPassword();
        String encoded = alreadyHashed ? rawPassword : passwordEncoder.encode(rawPassword);

        users entity = users.builder()
                .username(request.getUsername())
                .email(request.getEmail())
                .passwordHash(encoded)
                .firstName(request.getFirstName())
                .lastName(request.getLastName())
                .otherName(request.getOtherName())
                .phoneNumber(request.getPhoneNumber())
                .forcePasswordChange(request.getForcePasswordChange() != null ? request.getForcePasswordChange() : true)
                .createdBy(request.getCreatedBy())
                .build();

        users saved = usersDao.save(entity);

        roles assignedRole = resolveRoleByNameOrThrow(request.getRoleName());
        userRolesDao.save(user_roles.builder()
            .userId(saved.getId())
            .roleId(assignedRole.getId())
            .build());
        publishUserRoleAssigned(saved, assignedRole, saved.getCreatedBy());

        String fullName = saved.getFirstName() + " " + saved.getLastName();
        eventPublisher.publish(
                KafkaTopicConstants.NOTIFICATION_EVENTS,
                saved.getId().toString(),
                NotificationRequestedEvent.builder()
                        .notificationType("UserCreatedEvent")
                        .recipients(List.of(
                                RecipientInfo.builder()
                                        .userId(saved.getId().toString())
                                        .name(fullName)
                                        .email(saved.getEmail())
                                        .role("user")
                                        .build(),
                                RecipientInfo.builder()
                                        .name("System Admin")
                                        .role("admin")
                                        .build()
                        ))
                        .templateVariables(Map.of(
                                "recipientName", fullName,
                                "username", saved.getUsername(),
                                "email", saved.getEmail(),
                                "role", assignedRole.getRoleName(),
                                "temporaryPassword", rawPassword
                        ))
                        .channels(List.of("EMAIL", "IN_APP"))
                        .build()
        );

        return saved;
    }

    /**
     * Transactional bulk import (2.11): validates every row up front (required fields, role
     * existence, username/email uniqueness against both the database and the rest of the batch) and
     * only inserts once the whole batch is clean — a typo in row 40 of a 200-row rollout no
     * longer leaves 39 users silently created before the failure, which is what a client-side loop
     * over {@code POST /users} would do.
     */
    @Transactional
    public UserImportResult bulkImport(List<UserImportRow> rows, UUID actorId) {
        List<UserImportResult.RowError> errors = new ArrayList<>();
        Set<String> seenUsernames = new HashSet<>();
        Set<String> seenEmails = new HashSet<>();

        for (int i = 0; i < rows.size(); i++) {
            UserImportRow row = rows.get(i);
            int rowNum = i + 1;
            String username = row.getUsername();

            if (username == null || username.isBlank()) {
                errors.add(importError(rowNum, username, "username is required"));
                continue;
            }
            if (row.getEmail() == null || row.getEmail().isBlank()) {
                errors.add(importError(rowNum, username, "email is required"));
                continue;
            }
            if (row.getFirstName() == null || row.getFirstName().isBlank()
                    || row.getLastName() == null || row.getLastName().isBlank()) {
                errors.add(importError(rowNum, username, "firstName and lastName are required"));
                continue;
            }
            String normalizedRoleName = normalizeRoleName(row.getRoleName());
            if (normalizedRoleName == null || _roles_repository.findByRoleName(normalizedRoleName).isEmpty()) {
                errors.add(importError(rowNum, username, "Unknown role: " + row.getRoleName()));
                continue;
            }
            if (usersRepository.existsByUsername(username) || !seenUsernames.add(username)) {
                errors.add(importError(rowNum, username, "Username already exists or is duplicated in this file"));
                continue;
            }
            if (usersRepository.existsByEmail(row.getEmail()) || !seenEmails.add(row.getEmail())) {
                errors.add(importError(rowNum, username, "Email already exists or is duplicated in this file"));
            }
        }

        if (!errors.isEmpty()) {
            return UserImportResult.builder()
                    .success(false).totalRows(rows.size()).createdCount(0).errors(errors).build();
        }

        int created = 0;
        for (UserImportRow row : rows) {
            UserRequest request = UserRequest.builder()
                    .username(row.getUsername())
                    .email(row.getEmail())
                    .password(row.getPassword())
                    .firstName(row.getFirstName())
                    .lastName(row.getLastName())
                    .otherName(row.getOtherName())
                    .phoneNumber(row.getPhoneNumber())
                    .roleName(normalizeRoleName(row.getRoleName()))
                    .forcePasswordChange(row.getForcePasswordChange() != null ? row.getForcePasswordChange() : true)
                    .createdBy(actorId)
                    .build();
            create(request);
            created++;
        }

        return UserImportResult.builder()
                .success(true).totalRows(rows.size()).createdCount(created).errors(List.of()).build();
    }

    private UserImportResult.RowError importError(int rowNum, String username, String message) {
        return UserImportResult.RowError.builder().rowIndex(rowNum).username(username).message(message).build();
    }

    public Optional<users> findById(UUID id) {
        return usersDao.findById(id);
    }

    public List<users> findAll() {
        return usersDao.findAll();
    }

    public List<UserResponse> findAllEnriched() {
        List<users> allUsers = usersDao.findAll();
        List<roles> allRoles = roleService.findAll();

        Map<UUID, String> roleNameMap = allRoles.stream()
                .collect(Collectors.toMap(roles::getId, roles::getRoleName));

        Map<UUID, List<user_roles>> userRolesMap = new HashMap<>();
        for (users u : allUsers) {
            userRolesMap.put(u.getId(), userRolesDao.findByUserId(u.getId()));
        }

        return allUsers.stream().map(u -> {
            List<UserResponse.RoleInfo> roleInfos = userRolesMap
                    .getOrDefault(u.getId(), Collections.emptyList()).stream()
                    .map(ur -> UserResponse.RoleInfo.builder()
                            .roleId(ur.getRoleId())
                            .roleName(roleNameMap.getOrDefault(ur.getRoleId(), ""))
                            .build())
                    .collect(Collectors.toList());

            return toResponse(u, roleInfos);
        }).collect(Collectors.toList());
    }

    public UserResponse toEnrichedResponse(users u) {
        List<user_roles> urs = userRolesDao.findByUserId(u.getId());
        List<roles> allRoles = roleService.findAll();
        Map<UUID, String> roleNameMap = allRoles.stream()
                .collect(Collectors.toMap(roles::getId, roles::getRoleName));

        List<UserResponse.RoleInfo> roleInfos = urs.stream()
                .map(ur -> UserResponse.RoleInfo.builder()
                        .roleId(ur.getRoleId())
                        .roleName(roleNameMap.getOrDefault(ur.getRoleId(), ""))
                        .build())
                .collect(Collectors.toList());

        return toResponse(u, roleInfos);
    }

    private UserResponse toResponse(users u, List<UserResponse.RoleInfo> roleInfos) {
        return UserResponse.builder()
                .id(u.getId())
                .username(u.getUsername())
                .email(u.getEmail())
                .firstName(u.getFirstName())
                .lastName(u.getLastName())
                .otherName(u.getOtherName())
                .phoneNumber(u.getPhoneNumber())
                .status(u.getStatus())
                .forcePasswordChange(u.getForcePasswordChange())
                .createdAt(u.getCreatedAt())
                .updatedAt(u.getUpdatedAt())
                .createdBy(u.getCreatedBy())
                .updatedBy(u.getUpdatedBy())
                .roles(roleInfos)
                .build();
    }

    /**
     * Server-side filtered, paged user list — the full {@link #findAllEnriched()} scan doesn't
     * hold up once membership grows past a few hundred rows.
     */
    public Map<String, Object> searchEnriched(String query, String status, int page, int size) {
        return searchEnriched(query, status, null, page, size);
    }

    /**
     * @param permission When set (e.g. "MEMBERSHIP:APPROVE"), restricts results to users whose
     *                    assigned role(s) grant that authority — backs "who is eligible to do X"
     *                    pickers instead of listing every user.
     */
    public Map<String, Object> searchEnriched(String query, String status, String permission, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 200),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        String normalizedQuery = (query == null || query.isBlank()) ? null : query.trim();
        String normalizedStatus = (status == null || status.isBlank()) ? null : status.trim();
        String normalizedPermission = (permission == null || permission.isBlank()) ? null : permission.trim();
        Page<users> result = normalizedPermission != null
                ? usersRepository.searchEligible(normalizedQuery, normalizedStatus, normalizedPermission, pageable)
                : usersRepository.search(normalizedQuery, normalizedStatus, pageable);

        List<roles> allRoles = roleService.findAll();
        Map<UUID, String> roleNameMap = allRoles.stream()
                .collect(Collectors.toMap(roles::getId, roles::getRoleName));

        List<UserResponse> content = result.getContent().stream().map(u -> {
            List<user_roles> urs = userRolesDao.findByUserId(u.getId());
            List<UserResponse.RoleInfo> roleInfos = urs.stream()
                    .map(ur -> UserResponse.RoleInfo.builder()
                            .roleId(ur.getRoleId())
                            .roleName(roleNameMap.getOrDefault(ur.getRoleId(), ""))
                            .build())
                    .collect(Collectors.toList());

            return toResponse(u, roleInfos);
        }).collect(Collectors.toList());

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("content", content);
        response.put("page", result.getNumber());
        response.put("size", result.getSize());
        response.put("totalElements", result.getTotalElements());
        response.put("totalPages", result.getTotalPages());
        return response;
    }

    /** Counts of users per lifecycle status, for KPI tiles — avoids fetching the full user list. */
    public Map<String, Long> getStatusCounts() {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (users_repository.UserStatusCount row : usersRepository.countGroupedByStatus()) {
            counts.put(row.getStatus(), row.getTotal());
        }
        return counts;
    }

    /**
     * Dedicated lifecycle-status transition endpoint. The controller-level {@code @PreAuthorize}
     * requires USER:UPDATE / USER:SUSPEND / USER:DELETE. This method's job is capturing the
     * compliance reason in login_history and publishing {@link UserStatusChangedEvent} for
     * downstream workflows.
     */
    @Transactional
    public UserResponse changeStatus(UUID id, String newStatus, String reason,
                                     UUID actorId, String ipAddress, String userAgent) {
        if (newStatus == null || !VALID_STATUSES.contains(newStatus)) {
            throw new IllegalArgumentException("Unsupported status: " + newStatus);
        }

        users user = usersDao.findById(id)
                .orElseThrow(() -> new RuntimeException("User not found: " + id));
        String previousStatus = user.getStatus();

        user.setStatus(newStatus);
        user.setUpdatedBy(actorId);
        users saved = usersDao.save(user);

        // Immediate mid-session lockout: any logged-in device holding a refresh token for this
        // user must lose it the moment the account leaves ACTIVE, not at its next rotation.
        // (Access JWTs are handled by AuthService#validateJwtToken's live status check; this
        // closes the refresh path so the SPA's silent-refresh cannot resurrect the session.)
        if (!"ACTIVE".equals(newStatus)) {
            int revoked = sessionService.revokeAllForUser(saved.getId(), null, SessionService.REASON_USER_REVOKED);
            log.info("Status change {} -> {} for user {}: revoked {} active session(s)",
                    previousStatus, newStatus, saved.getId(), revoked);
        }

        loginHistoryService.record(saved.getId(), saved.getEmail(), login_history.USER_STATUS_CHANGED,
                previousStatus + " -> " + newStatus + (reason != null && !reason.isBlank() ? " (" + reason + ")" : ""),
                ipAddress, userAgent);

        eventPublisher.publish(KafkaTopicConstants.AUTHENTICATION_EVENTS, saved.getId().toString(),
                UserStatusChangedEvent.builder()
                        .userId(saved.getId())
                        .email(saved.getEmail())
                        .previousStatus(previousStatus)
                        .newStatus(newStatus)
                        .reason(reason)
                        .changedBy(actorId != null ? actorId.toString() : null)
                        .changedAt(Instant.now())
                        .build());

        return toEnrichedResponse(saved);
    }

    public Optional<users> findByUsername(String username) {
        return usersDao.findAll().stream()
                .filter(u -> u.getUsername().equals(username))
                .findFirst();
    }

    public Optional<users> findByEmail(String email) {
        return usersDao.findAll().stream()
                .filter(u -> u.getEmail().equals(email))
                .findFirst();
    }

    @Transactional
    public users update(UUID id, UserRequest request) {
        return usersDao.findById(id).map(existing -> {
            String statusBeforeUpdate = existing.getStatus();
            if (request.getUsername() != null) existing.setUsername(request.getUsername());
            if (request.getEmail() != null) existing.setEmail(request.getEmail());
            if (request.getFirstName() != null) existing.setFirstName(request.getFirstName());
            if (request.getLastName() != null) existing.setLastName(request.getLastName());
            if (request.getOtherName() != null) existing.setOtherName(request.getOtherName());
            if (request.getPhoneNumber() != null) existing.setPhoneNumber(request.getPhoneNumber());
            if (request.getStatus() != null) existing.setStatus(request.getStatus());
            if (request.getForcePasswordChange() != null) existing.setForcePasswordChange(request.getForcePasswordChange());
            if (request.getUpdatedBy() != null) existing.setUpdatedBy(request.getUpdatedBy());

            boolean passwordChanged = request.getPassword() != null
                    && !request.getPassword().isBlank()
                    && !request.getPassword().startsWith("$2a$");
            if (passwordChanged) {
                passwordPolicyService.validate(request.getPassword());
                if (existing.getPasswordHash() != null
                        && passwordEncoder.matches(request.getPassword(), existing.getPasswordHash())) {
                    throw new IllegalArgumentException("New password must be different from the current password");
                }
                existing.setPasswordHash(passwordEncoder.encode(request.getPassword()));
                existing.setPasswordChangedAt(LocalDateTime.now());
            }

            users saved = usersDao.save(existing);

            // Same immediate-lockout contract as {@link #changeStatus}: the generic user-edit
            // endpoint can also move an account out of ACTIVE, so it must kill live refresh
            // sessions too — otherwise PUT /users/{id} would be a lockout bypass.
            if (request.getStatus() != null && !"ACTIVE".equals(request.getStatus())
                    && !request.getStatus().equals(statusBeforeUpdate)) {
                int revoked = sessionService.revokeAllForUser(saved.getId(), null, SessionService.REASON_USER_REVOKED);
                log.info("Status edit {} -> {} for user {}: revoked {} active session(s)",
                        statusBeforeUpdate, request.getStatus(), saved.getId(), revoked);
            }

            if (request.getRoleName() != null && !request.getRoleName().isBlank()) {
                updateUserRole(saved, request.getRoleName(), saved.getUpdatedBy());
            }

            if (passwordChanged) {
                String fullName = saved.getFirstName() + " " + saved.getLastName();
                eventPublisher.publish(
                        KafkaTopicConstants.NOTIFICATION_EVENTS,
                        saved.getId().toString(),
                        NotificationRequestedEvent.builder()
                                .notificationType("PasswordChangedEvent")
                                .recipients(List.of(
                                        RecipientInfo.builder()
                                                .userId(saved.getId().toString())
                                                .name(fullName)
                                                .email(saved.getEmail())
                                                .role("user")
                                                .build()
                                ))
                                .templateVariables(Map.of(
                                        "recipientName", fullName,
                                        "username", saved.getUsername(),
                                        "email", saved.getEmail()
                                ))
                                .channels(List.of("EMAIL"))
                                .build()
                );
            }

            return saved;
        }).orElseThrow(() -> new RuntimeException("User not found: " + id));
    }

    /**
     * Swaps a user's role link(s) to the given role name, publishing
     * {@link UserRoleRevokedEvent}/{@link UserRoleAssignedEvent} for the transition. No-ops if
     * the user already holds exactly that role.
     */
    private void updateUserRole(users user, String newRoleName, UUID actorId) {
        roles newRole = resolveRoleByNameOrThrow(newRoleName);

        List<user_roles> current = userRolesDao.findByUserId(user.getId());
        boolean alreadyHasOnlyThisRole = current.size() == 1
                && current.get(0).getRoleId().equals(newRole.getId());
        if (alreadyHasOnlyThisRole) {
            return;
        }

        for (user_roles ur : current) {
            _roles_repository.findById(ur.getRoleId()).ifPresent(oldRole ->
                    publishUserRoleEvent(false, user, oldRole, actorId));
            userRolesDao.deleteById(ur.getId());
        }

        userRolesDao.save(user_roles.builder()
                .userId(user.getId())
                .roleId(newRole.getId())
                .build());
        publishUserRoleEvent(true, user, newRole, actorId);
    }

    private roles resolveRoleByNameOrThrow(String roleName) {
        String normalized = normalizeRoleName(roleName);
        if (normalized == null) {
            throw new IllegalArgumentException("roleName is required");
        }
        return _roles_repository.findByRoleName(normalized)
                .orElseThrow(() -> new IllegalArgumentException("Unknown role: " + roleName));
    }

    private String normalizeRoleName(String roleName) {
        if (roleName == null || roleName.isBlank()) {
            return null;
        }
        return roleName.trim().toUpperCase(Locale.ROOT);
    }

    private void publishUserRoleAssigned(users user, roles role, UUID actorId) {
        publishUserRoleEvent(true, user, role, actorId);
    }

    private void publishUserRoleEvent(boolean assigned, users user, roles role, UUID actorId) {
        String actorIdStr = actorId != null ? actorId.toString() : null;
        if (assigned) {
            eventPublisher.publish(KafkaTopicConstants.AUTHENTICATION_EVENTS, user.getId().toString(),
                    UserRoleAssignedEvent.builder()
                            .userId(user.getId())
                            .username(user.getUsername())
                            .roleId(role.getId())
                            .roleName(role.getRoleName())
                            .assignedBy(actorIdStr)
                            .assignedAt(Instant.now())
                            .build());
        } else {
            eventPublisher.publish(KafkaTopicConstants.AUTHENTICATION_EVENTS, user.getId().toString(),
                    UserRoleRevokedEvent.builder()
                            .userId(user.getId())
                            .username(user.getUsername())
                            .roleId(role.getId())
                            .roleName(role.getRoleName())
                            .revokedBy(actorIdStr)
                            .revokedAt(Instant.now())
                            .build());
        }
    }

    /** "What can this user actually do?" — flattens role → role_permissions → permissions for the Access tab. */
    public Map<String, Object> getEffectivePermissions(UUID userId) {
        users user = usersDao.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found: " + userId));

        List<user_roles> userRoles = userRolesDao.findByUserId(userId);
        List<roles> allRoles = roleService.findAll();
        Map<UUID, String> roleNameMap = allRoles.stream()
                .collect(Collectors.toMap(roles::getId, roles::getRoleName));

        Map<UUID, List<String>> roleNamesByPermissionId = new LinkedHashMap<>();
        for (user_roles ur : userRoles) {
            String roleName = roleNameMap.getOrDefault(ur.getRoleId(), "");
            for (role_permissions rp : rolePermissionsDao.findByRoleId(ur.getRoleId())) {
                roleNamesByPermissionId.computeIfAbsent(rp.getPermissionId(), k -> new ArrayList<>()).add(roleName);
            }
        }

        List<Map<String, Object>> permissionEntries = new ArrayList<>();
        for (Map.Entry<UUID, List<String>> entry : roleNamesByPermissionId.entrySet()) {
            permissionService.findById(entry.getKey()).ifPresent(perm -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", perm.getId());
                m.put("resource", perm.getResource());
                m.put("action", perm.getAction());
                m.put("description", perm.getDescription());
                m.put("viaRoles", entry.getValue());
                permissionEntries.add(m);
            });
        }
        permissionEntries.sort(Comparator.comparing((Map<String, Object> m) -> (String) m.get("resource"))
                .thenComparing(m -> (String) m.get("action")));

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("userId", userId);
        response.put("username", user.getUsername());
        response.put("roles", userRoles.stream()
                .map(ur -> Map.of("roleId", (Object) ur.getRoleId(),
                        "roleName", (Object) roleNameMap.getOrDefault(ur.getRoleId(), "")))
                .toList());
        response.put("permissions", permissionEntries);
        response.put("totalPermissions", permissionEntries.size());
        return response;
    }
}
