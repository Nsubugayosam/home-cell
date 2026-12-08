package com.nilechainlabs.cell.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.List;
import java.util.UUID;

/**
 * Current-actor holder, read straight off the authenticated request's JWT (populated by Spring
 * Security's resource-server filter chain via {@link JwtAuthenticationConverterFactory} — no
 * separate filter/interceptor needed since every claim this needs is already on the token).
 * {@code sub} carries the user's email, {@code userId}/{@code username} are explicit claims.
 * Copied verbatim from authentication-service.
 */
public final class RequestContext {

    private RequestContext() {
    }

    private static JwtAuthenticationToken jwtAuthentication() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication instanceof JwtAuthenticationToken jwtAuthenticationToken
                ? jwtAuthenticationToken
                : null;
    }

    public static UUID getUserId() {
        JwtAuthenticationToken auth = jwtAuthentication();
        if (auth == null) {
            return null;
        }
        String userId = auth.getToken().getClaimAsString("userId");
        return userId != null ? UUID.fromString(userId) : null;
    }

    public static UUID getRequiredUserId() {
        UUID userId = getUserId();
        if (userId == null) {
            throw new IllegalStateException("No authenticated user in the current request context");
        }
        return userId;
    }

    public static String getUsername() {
        JwtAuthenticationToken auth = jwtAuthentication();
        return auth != null ? auth.getToken().getClaimAsString("username") : null;
    }

    public static String getEmail() {
        JwtAuthenticationToken auth = jwtAuthentication();
        return auth != null ? auth.getToken().getSubject() : null;
    }

    /** Whether the current authentication carries the given {@code RESOURCE:ACTION} authority —
     *  used where a service-layer decision needs to branch on a permission the controller-level
     *  {@code @PreAuthorize} didn't already require (e.g. location privacy filtering). */
    public static boolean hasAuthority(String authority) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals(authority));
    }

    /** Role names off the {@code roles} claim — used for the object-level "is this caller
     *  unrestricted, or only a CELL_LEADER scoped to their own cell(s)?" check (Document 4 §33).
     *  Not needed by authentication-service's copy of this class, so it wasn't there; added here
     *  because Cell Service actually uses it. */
    @SuppressWarnings("unchecked")
    public static List<String> getRoles() {
        JwtAuthenticationToken auth = jwtAuthentication();
        if (auth == null) {
            return List.of();
        }
        Object claim = auth.getToken().getClaims().get("roles");
        if (!(claim instanceof List<?> values)) {
            return List.of();
        }
        return ((List<Object>) values).stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .toList();
    }
}
