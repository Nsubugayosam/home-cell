package com.nilechainlabs.authentication.controller;

import com.nilechainlabs.authentication.model.login_history;
import com.nilechainlabs.authentication.model.permissions;
import com.nilechainlabs.authentication.model.role_permissions;
import com.nilechainlabs.authentication.model.roles;
import com.nilechainlabs.authentication.model.user_roles;
import com.nilechainlabs.authentication.model.users;
import com.nilechainlabs.authentication.repository.users_repository;
import com.nilechainlabs.authentication.service.LoginHistoryService;
import com.nilechainlabs.authentication.service.PermissionService;
import com.nilechainlabs.authentication.service.RolePermissionService;
import com.nilechainlabs.authentication.service.RoleService;
import com.nilechainlabs.authentication.service.UserRoleService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * TSK-176: CSV export for the three small, snapshot-shaped screens (permission matrix, a role's
 * assigned members, a user's login history) — none realistically approach a size where
 * server-side/async generation is needed (see audit-events export for the one screen that does,
 * AuditEventsExportController). Each endpoint is gated by its own EXPORT authority, not the
 * screen's VIEW authority — exporting is a distinct, more sensitive action than on-screen viewing.
 */
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class ExportController {

    private final RoleService roleService;
    private final PermissionService permissionService;
    private final RolePermissionService rolePermissionService;
    private final UserRoleService userRoleService;
    private final users_repository usersRepository;
    private final LoginHistoryService loginHistoryService;

    @GetMapping("/permissions/matrix/export")
    @PreAuthorize("hasAuthority('PERMISSION:EXPORT')")
    public ResponseEntity<byte[]> exportPermissionMatrix() {
        List<roles> roleList = roleService.findAll().stream()
                .filter(r -> !"INACTIVE".equals(r.getStatus()))
                .toList();
        List<permissions> permissionList = permissionService.findAll();
        List<role_permissions> grants = rolePermissionService.findAll();

        Map<UUID, Set<UUID>> permissionIdsByRole = new HashMap<>();
        for (role_permissions rp : grants) {
            permissionIdsByRole.computeIfAbsent(rp.getRoleId(), k -> new HashSet<>()).add(rp.getPermissionId());
        }

        StringBuilder csv = new StringBuilder();
        csv.append("Permission");
        for (roles role : roleList) {
            csv.append(',').append(csvField(role.getRoleName()));
        }
        csv.append('\n');

        for (permissions p : permissionList) {
            csv.append(csvField(p.getResource() + ":" + p.getAction()));
            for (roles role : roleList) {
                boolean granted = permissionIdsByRole.getOrDefault(role.getId(), Set.of()).contains(p.getId());
                csv.append(',').append(granted ? "Y" : "N");
            }
            csv.append('\n');
        }

        return csvResponse(csv.toString(), "permission_matrix.csv");
    }

    @GetMapping("/roles/{roleId}/members/export")
    @PreAuthorize("hasAuthority('ROLE:EXPORT')")
    public ResponseEntity<byte[]> exportRoleMembers(@PathVariable UUID roleId) {
        List<user_roles> assignments = userRoleService.findByRoleId(roleId);
        List<UUID> userIds = assignments.stream().map(user_roles::getUserId).toList();
        List<users> members = userIds.isEmpty() ? List.of() : usersRepository.findAllById(userIds);

        StringBuilder csv = new StringBuilder();
        csv.append("Username,Email,First Name,Last Name,Status,Assigned At\n");
        Map<UUID, String> assignedAtByUser = assignments.stream()
                .collect(Collectors.toMap(user_roles::getUserId,
                        ur -> ur.getAssignedAt() != null ? ur.getAssignedAt().toString() : "",
                        (a, b) -> a));
        for (users u : members) {
            csv.append(csvField(u.getUsername())).append(',')
               .append(csvField(u.getEmail())).append(',')
               .append(csvField(u.getFirstName())).append(',')
               .append(csvField(u.getLastName())).append(',')
               .append(csvField(u.getStatus())).append(',')
               .append(csvField(assignedAtByUser.getOrDefault(u.getId(), "")))
               .append('\n');
        }

        return csvResponse(csv.toString(), "role_" + roleId + "_members.csv");
    }

    @GetMapping("/users/{id}/login-history/export")
    @PreAuthorize("hasAuthority('USER:EXPORT')")
    public ResponseEntity<byte[]> exportLoginHistory(@PathVariable UUID id) {
        List<login_history> events = loginHistoryService.exportForUser(id);

        StringBuilder csv = new StringBuilder();
        csv.append("Timestamp,Event Type,Detail,IP Address\n");
        for (login_history e : events) {
            csv.append(csvField(e.getCreatedAt() != null ? e.getCreatedAt().toString() : "")).append(',')
               .append(csvField(e.getEventType())).append(',')
               .append(csvField(e.getDetail())).append(',')
               .append(csvField(e.getIpAddress()))
               .append('\n');
        }

        return csvResponse(csv.toString(), "user_" + id + "_login_history.csv");
    }

    private ResponseEntity<byte[]> csvResponse(String csv, String filename) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    private String csvField(String value) {
        if (value == null) return "";
        boolean needsQuoting = value.contains(",") || value.contains("\"") || value.contains("\n");
        String escaped = value.replace("\"", "\"\"");
        return needsQuoting ? "\"" + escaped + "\"" : escaped;
    }
}
