package com.nilechainlabs.discovery.security;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

/**
 * Builds the {@link JwtDecoder} used to validate authentication-service issued access tokens.
 * Platform-wide, tokens are signed HS512 with a shared secret ({@code JwtUtils} on
 * authentication-service) — Spring Boot has no built-in property to select the MAC algorithm for a
 * secret-key-based decoder, so this is built explicitly rather than left to autoconfiguration.
 */
public final class JwtDecoderFactory {

    private JwtDecoderFactory() {
    }

    public static JwtDecoder create(String secret) {
        SecretKeySpec key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA512");
        return NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS512).build();
    }
}
