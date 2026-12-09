package com.nilechainlabs.notification.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.UUID;

public final class RequestContext {
    private RequestContext() {}

    public static UUID getRequiredUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken auth)) {
            throw new IllegalStateException("No authenticated user in the current request context");
        }
        String userId = auth.getToken().getClaimAsString("userId");
        if (userId == null) {
            throw new IllegalStateException("userId claim missing from token");
        }
        return UUID.fromString(userId);
    }
}
