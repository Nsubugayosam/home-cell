package com.nilechainlabs.membership.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.List;
import java.util.UUID;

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

    public static boolean hasAuthority(String authority) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals(authority));
    }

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
