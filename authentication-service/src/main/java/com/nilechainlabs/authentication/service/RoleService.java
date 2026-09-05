package com.nilechainlabs.authentication.service;

import com.nilechainlabs.authentication.events.RoleCreatedEvent;
import com.nilechainlabs.authentication.events.RoleStatusChangedEvent;
import com.nilechainlabs.authentication.kafka.EventPublisher;
import com.nilechainlabs.authentication.kafka.KafkaTopicConstants;
import com.nilechainlabs.authentication.dao.role_permissions_dao;
import com.nilechainlabs.authentication.dao.roles_dao;
import com.nilechainlabs.authentication.dto.RoleRequest;
import com.nilechainlabs.authentication.model.role_permissions;
import com.nilechainlabs.authentication.model.roles;
import com.nilechainlabs.authentication.repository.roles_repository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RoleService {
    private final roles_dao rolesDao;
    private final roles_repository rolesRepository;
    private final role_permissions_dao rolePermissionsDao;
    private final EventPublisher eventPublisher;

    /** {@code PENDING_APPROVAL}/{@code REJECTED} only ever existed for the maker-checker workflow,
     *  which Home Cell doesn't use — a role is either usable or it isn't. */
    private static final Set<String> VALID_STATUSES = Set.of("ACTIVE", "INACTIVE");

    @Transactional
    public roles create(RoleRequest request) {
        // Normalized on write because findByRoleName() normalizes on read — a role stored with
        // any other casing could never be found by name again.
        roles entity = roles.builder()
                .roleName(requireAvailableRoleName(request.getRoleName()))
                .description(request.getDescription())
                .status("ACTIVE")
                .createdBy(request.getCreatedBy())
                .build();

        roles saved = rolesDao.save(entity);

        if (request.getPermissionIds() != null) {
            for (UUID permId : request.getPermissionIds()) {
                rolePermissionsDao.save(role_permissions.builder()
                        .roleId(saved.getId())
                        .permissionId(permId)
                        .build());
            }
        }

        publishRoleCreated(saved);
        return saved;
    }

    public Optional<roles> findById(UUID id) {
        return rolesDao.findById(id);
    }

    public List<roles> findAll() {
        return rolesDao.findAll();
    }

    public Optional<roles> findByRoleName(String roleName) {
        if (roleName == null || roleName.isBlank()) {
            return Optional.empty();
        }
        return rolesRepository.findByRoleName(normalizeRoleName(roleName));
    }

    private String normalizeRoleName(String roleName) {
        return roleName.trim().toUpperCase(Locale.ROOT);
    }

    /**
     * Normalizes a proposed role name and rejects it if the slug is already taken.
     *
     * <p>Both create and clone route through here. Cloning in particular used to accept whatever
     * name the caller sent — including the UI's old "{@code <SOURCE>-copy}" suggestion, whose
     * lowercase suffix and hyphen are not valid role slugs — and a second clone of the same
     * source silently produced a duplicate name.
     */
    private String requireAvailableRoleName(String roleName) {
        if (roleName == null || roleName.isBlank()) {
            throw new IllegalArgumentException("Role name is required");
        }
        String normalized = normalizeRoleName(roleName);
        if (rolesRepository.findByRoleName(normalized).isPresent()) {
            throw new IllegalArgumentException("Role already exists: " + normalized);
        }
        return normalized;
    }

    /** Role field/permission edits. Status transitions go through {@link #changeStatus}. */
    @Transactional
    public roles update(UUID id, RoleRequest request) {
        return rolesDao.findById(id).map(existing -> {
            if (request.getRoleName() != null) {
                existing.setRoleName(request.getRoleName());
            }
            if (request.getDescription() != null) {
                existing.setDescription(request.getDescription());
            }
            if (request.getUpdatedBy() != null) {
                existing.setUpdatedBy(request.getUpdatedBy());
            }

            roles saved = rolesDao.save(existing);

            if (request.getPermissionIds() != null) {
                rolePermissionsDao.deleteByRoleId(id);
                for (UUID permId : request.getPermissionIds()) {
                    rolePermissionsDao.save(role_permissions.builder()
                            .roleId(id)
                            .permissionId(permId)
                            .build());
                }
            }

            return saved;
        }).orElseThrow(() -> new RuntimeException("Role not found: " + id));
    }

    /** Dedicated lifecycle-status transition (ACTIVE &lt;-&gt; INACTIVE). */
    @Transactional
    public roles changeStatus(UUID id, String newStatus, String reason, UUID actorId) {
        if (newStatus == null || !VALID_STATUSES.contains(newStatus)) {
            throw new IllegalArgumentException("Unsupported status: " + newStatus);
        }

        roles existing = rolesDao.findById(id)
                .orElseThrow(() -> new RuntimeException("Role not found: " + id));
        String previousStatus = existing.getStatus();

        existing.setStatus(newStatus);
        existing.setUpdatedBy(actorId);
        roles saved = rolesDao.save(existing);

        eventPublisher.publish(KafkaTopicConstants.AUTHENTICATION_EVENTS, saved.getId().toString(),
                RoleStatusChangedEvent.builder()
                        .roleId(saved.getId())
                        .roleName(saved.getRoleName())
                        .previousStatus(previousStatus)
                        .newStatus(newStatus)
                        .reason(reason)
                        .changedBy(actorId != null ? actorId.toString() : null)
                        .changedAt(Instant.now())
                        .build());

        return saved;
    }

    /** Clones a role's name-derived copy plus its full permission set. */
    @Transactional
    public roles clone(UUID id, String newRoleName, UUID actorId) {
        roles source = rolesDao.findById(id)
                .orElseThrow(() -> new RuntimeException("Role not found: " + id));

        roles cloned = roles.builder()
                .roleName(requireAvailableRoleName(newRoleName))
                .description("Cloned from \"" + source.getRoleName() + "\""
                        + (source.getDescription() != null && !source.getDescription().isBlank()
                                ? ": " + source.getDescription() : ""))
                .status("ACTIVE")
                .createdBy(actorId)
                .build();
        roles saved = rolesDao.save(cloned);

        for (role_permissions rp : rolePermissionsDao.findByRoleId(id)) {
            rolePermissionsDao.save(role_permissions.builder()
                    .roleId(saved.getId())
                    .permissionId(rp.getPermissionId())
                    .build());
        }

        publishRoleCreated(saved);
        return saved;
    }

    @Transactional
    public void deleteById(UUID id) {
        rolePermissionsDao.deleteByRoleId(id);
        rolesDao.deleteById(id);
    }

    private void publishRoleCreated(roles saved) {
        eventPublisher.publish(KafkaTopicConstants.AUTHENTICATION_EVENTS, saved.getId().toString(),
                RoleCreatedEvent.builder()
                        .roleId(saved.getId())
                        .roleName(saved.getRoleName())
                        .description(saved.getDescription())
                        .status(saved.getStatus())
                        .createdBy(saved.getCreatedBy() != null ? saved.getCreatedBy().toString() : null)
                        .createdAt(Instant.now())
                        .build());
    }
}
