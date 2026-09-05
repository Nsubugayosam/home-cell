package com.nilechainlabs.authentication.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.UUID;

/**
 * Current-actor holder, read straight off the authenticated request's JWT (populated by Spring
 * Security's resource-server filter chain via {@link JwtAuthenticationConverterFactory} — no
 * separate filter/interceptor needed since every claim this needs is already on the token).
 * {@code sub} carries the user's email (see {@code JwtUtils#generateToken}), {@code userId}/
 * {@code username} are explicit claims.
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
}
