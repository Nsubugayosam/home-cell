package com.nilechainlabs.membership.security;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

public final class JwtAuthenticationConverterFactory {

    private JwtAuthenticationConverterFactory() {
    }

    public static Converter<Jwt, ? extends AbstractAuthenticationToken> create() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(JwtAuthenticationConverterFactory::extractAuthorities);
        return converter;
    }

    private static Collection<GrantedAuthority> extractAuthorities(Jwt jwt) {
        List<GrantedAuthority> authorities = new ArrayList<>();
        for (String authority : stringClaim(jwt, "authorities")) {
            authorities.add(new SimpleGrantedAuthority(authority));
        }
        for (String role : stringClaim(jwt, "roles")) {
            authorities.add(new SimpleGrantedAuthority("ROLE_" + role.toUpperCase(Locale.ROOT)));
        }
        return authorities;
    }

    @SuppressWarnings("unchecked")
    private static List<String> stringClaim(Jwt jwt, String claimName) {
        Object claim = jwt.getClaims().get(claimName);
        if (!(claim instanceof List<?> values)) {
            return List.of();
        }
        return ((List<Object>) values).stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .toList();
    }
}
