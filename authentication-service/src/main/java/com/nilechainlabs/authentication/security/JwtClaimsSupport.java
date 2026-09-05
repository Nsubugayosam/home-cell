package com.nilechainlabs.authentication.security;

import io.jsonwebtoken.Jws;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;

/**
 * Single shared claims-parsing/signature-verification helper — every {@code JwtUtils} claim getter
 * delegates here instead of independently calling {@code Jwts.parser()...} at each call site, so a
 * claims-shape change or algorithm rotation only has to be found and re-applied in one place.
 * Tokens are signed HS512 with a shared secret.
 */
public final class JwtClaimsSupport {

    private JwtClaimsSupport() {
    }

    public static Jws<io.jsonwebtoken.Claims> parse(String token, String secret) {
        SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token);
    }
}
