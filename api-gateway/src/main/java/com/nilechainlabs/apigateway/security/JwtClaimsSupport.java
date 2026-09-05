package com.nilechainlabs.apigateway.security;

import io.jsonwebtoken.Jws;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;

/**
 * Parses an authentication-service issued JWT without going through Spring Security's resource
 * server machinery — used where the gateway needs to read a claim out of a token (e.g. keying a
 * rate limiter) rather than authenticate the request itself. Platform-wide tokens are signed HS512
 * with a shared secret (see authentication-service's {@code JwtUtils}).
 */
public final class JwtClaimsSupport {

    private JwtClaimsSupport() {
    }

    public static Jws<io.jsonwebtoken.Claims> parse(String token, String secret) {
        SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token);
    }
}
