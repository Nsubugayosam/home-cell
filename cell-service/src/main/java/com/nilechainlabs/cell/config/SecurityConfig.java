package com.nilechainlabs.cell.config;

import com.nilechainlabs.cell.security.JwtAuthenticationConverterFactory;
import com.nilechainlabs.cell.security.JwtDecoderFactory;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Same shape as every other service's {@code SecurityConfig}: stateless JWT resource server,
 * method security enabled for {@code @PreAuthorize}, only {@code /actuator/health} public. Cell
 * Service has no public/unauthenticated endpoints of its own — unlike authentication-service,
 * every {@code /api/v1/cells/**} route requires a valid token plus the matching permission.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity(prePostEnabled = true)
public class SecurityConfig {

    @Value("${spring.security.oauth2.resourceserver.jwt.secret-key}")
    private String jwtSecret;

    // Spring Boot's secret-key-based resource-server autoconfiguration does not register a
    // JwtDecoder bean on its own — build it explicitly (same fix applied in every other service).
    @Bean
    public JwtDecoder jwtDecoder() {
        return JwtDecoderFactory.create(jwtSecret);
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers("/actuator/health").permitAll()
                        // Runtime log-level viewing/changing is an ops-admin capability, not
                        // something any authenticated user should have.
                        .requestMatchers("/actuator/loggers/**").hasAuthority("SYSTEM_CONFIG:VIEW")
                        .anyRequest().authenticated()
                )
                .headers(headers -> headers
                        .frameOptions(frame -> frame.deny())
                        .contentTypeOptions(conf -> conf.disable())
                )
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(jwt ->
                        jwt.jwtAuthenticationConverter(JwtAuthenticationConverterFactory.create())));

        return http.build();
    }
}
