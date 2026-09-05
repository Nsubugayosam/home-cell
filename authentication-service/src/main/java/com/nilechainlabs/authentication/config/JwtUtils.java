package com.nilechainlabs.authentication.config;

import com.nilechainlabs.authentication.security.JwtClaimsSupport;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.UUID;

/** Mints and reads this platform's access tokens. Minimal claims per Document 8:
 *  {@code sub}/{@code iss}/{@code aud}/{@code iat}/{@code exp}/{@code jti} plus
 *  {@code userId}/{@code username}/{@code authorities}/{@code roles}. */
@Component
public class JwtUtils {
    private static final Logger logger = LoggerFactory.getLogger(JwtUtils.class);

    // Same property SecurityConfig's JwtDecoder and every other service's decoder/converter read —
    // one secret, one property, instead of a parallel app.jwt.secret carrying the same env var.
    @Value("${spring.security.oauth2.resourceserver.jwt.secret-key}")
    private String jwtSecret;

    @Value("${app.jwt.expiration-ms}")
    private int jwtExpirationMs;

    public int getJwtExpirationMs() {
        return jwtExpirationMs;
    }

    public String generateToken(String subject, UUID userId, String username, List<String> authorities) {
        return generateToken(subject, userId, username, authorities, List.of());
    }

    public String generateToken(String subject, UUID userId, String username,
                                List<String> authorities, List<String> roleNames) {
        SecretKey key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));

        JwtBuilder builder = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(subject)
                .claim("userId", userId.toString())
                .claim("username", username)
                .claim("authorities", authorities)
                .claim("roles", roleNames);

        if (roleNames != null && !roleNames.isEmpty()) {
            builder.claim("role", roleNames.get(0));
        }

        return builder
                .issuedAt(new Date())
                .expiration(new Date((new Date()).getTime() + jwtExpirationMs))
                .signWith(key)
                .compact();
    }

    /** Every claim getter below delegates parsing/signature-verification to the single shared
     *  helper instead of independently calling {@code Jwts.parser()...} at each call site — a
     *  claims-shape change or algorithm rotation now only has to be found and re-applied in
     *  {@link JwtClaimsSupport}. */
    private Claims claims(String token) {
        return JwtClaimsSupport.parse(token, jwtSecret).getPayload();
    }

    public boolean validateJwtToken(String authToken) {
        try {
            JwtClaimsSupport.parse(authToken, jwtSecret);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            logger.error("Invalid JWT: {}", e.getMessage());
        }
        return false;
    }

    public String getEmailFromJwtToken(String token) {
        return claims(token).getSubject();
    }

    public List<String> getAuthoritiesFromJwtToken(String token) {
        Object authoritiesClaim = claims(token).get("authorities");
        if (!(authoritiesClaim instanceof List<?> authorities)) {
            return List.of();
        }
        return authorities.stream()
            .filter(String.class::isInstance)
            .map(String.class::cast)
            .toList();
    }

    public UUID getUserIdFromJwtToken(String token){
        return UUID.fromString(claims(token).get("userId", String.class));
    }

    public String getUsernameFromJwtToken(String token){
        return claims(token).get("username", String.class);
    }

    public List<String> getRolesFromJwtToken(String token) {
        Object rolesClaim = claims(token).get("roles");
        if (!(rolesClaim instanceof List<?> roles)) {
            return List.of();
        }
        return roles.stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .toList();
    }

    public String getRoleFromJwtToken(String token) {
        return claims(token).get("role", String.class);
    }
}
