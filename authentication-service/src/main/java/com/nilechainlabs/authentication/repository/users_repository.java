package com.nilechainlabs.authentication.repository;

import com.nilechainlabs.authentication.model.users;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface users_repository extends JpaRepository<users, java.util.UUID> {
    java.util.List<users> findAllByOrderByCreatedAtDesc();
    Optional<users> findByUsername(String username);
    Optional<users> findByEmail(String email);
    Boolean existsByEmail(String email);
    Boolean existsByUsername(String username);

    // CAST(:query AS string) forces a varchar bind: with a plain :query, Postgres types the
    // null parameter inside LOWER() as bytea and every unfiltered list 500s with
    // "function lower(bytea) does not exist".
    @Query("SELECT u FROM users u WHERE " +
           "(:query IS NULL OR " +
           " LOWER(u.username) LIKE LOWER(CONCAT('%', CAST(:query AS string), '%')) OR " +
           " LOWER(u.email) LIKE LOWER(CONCAT('%', CAST(:query AS string), '%')) OR " +
           " LOWER(u.firstName) LIKE LOWER(CONCAT('%', CAST(:query AS string), '%')) OR " +
           " LOWER(u.lastName) LIKE LOWER(CONCAT('%', CAST(:query AS string), '%'))) " +
           "AND (:status IS NULL OR u.status = :status)")
    Page<users> search(@Param("query") String query, @Param("status") String status, Pageable pageable);

    // Eligible-assignee search (e.g. "who can perform an inspection?") — same filters as search()
    // above, plus an EXISTS join through user_roles -> role_permissions -> permissions matching
    // "RESOURCE:ACTION". user_roles/role_permissions/permissions store plain UUID foreign keys
    // rather than mapped JPA relations, so the join is expressed as an uncorrelated multi-entity
    // subquery (valid JPQL) rather than a path expression like u.userRoles.
    @Query("SELECT u FROM users u WHERE " +
           "(:query IS NULL OR " +
           " LOWER(u.username) LIKE LOWER(CONCAT('%', CAST(:query AS string), '%')) OR " +
           " LOWER(u.email) LIKE LOWER(CONCAT('%', CAST(:query AS string), '%')) OR " +
           " LOWER(u.firstName) LIKE LOWER(CONCAT('%', CAST(:query AS string), '%')) OR " +
           " LOWER(u.lastName) LIKE LOWER(CONCAT('%', CAST(:query AS string), '%'))) " +
           "AND (:status IS NULL OR u.status = :status) " +
           "AND (:permission IS NULL OR EXISTS (" +
           "  SELECT 1 FROM user_roles ur, role_permissions rp, permissions p " +
           "  WHERE ur.userId = u.id AND rp.roleId = ur.roleId AND rp.permissionId = p.id " +
           "  AND CONCAT(p.resource, ':', p.action) = :permission))")
    Page<users> searchEligible(@Param("query") String query, @Param("status") String status,
                                @Param("permission") String permission, Pageable pageable);

    @Query("SELECT u.status AS status, COUNT(u) AS total FROM users u GROUP BY u.status")
    List<UserStatusCount> countGroupedByStatus();

    interface UserStatusCount {
        String getStatus();
        long getTotal();
    }
}
