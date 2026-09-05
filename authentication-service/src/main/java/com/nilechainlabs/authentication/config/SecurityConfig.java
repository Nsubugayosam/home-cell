package com.nilechainlabs.authentication.config;

import com.nilechainlabs.authentication.security.JwtAuthenticationConverterFactory;
import com.nilechainlabs.authentication.security.JwtDecoderFactory;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity(prePostEnabled = true)
public class SecurityConfig {

    @Value("${spring.security.oauth2.resourceserver.jwt.secret-key}")
    private String jwtSecret;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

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
                        .requestMatchers("/api/v1/auth/login",
                                         "/api/v1/auth/public/signup",
                                         "/api/v1/auth/verify-otp",
                                         "/api/v1/auth/resend-otp",
                                         "/api/v1/auth/validate",
                                         // Refresh/logout authenticate via the refresh token itself,
                                         // so they must work with an expired (or absent) access token.
                                         "/api/v1/auth/refresh",
                                         "/api/v1/auth/logout",
                                         // The forgot-password flow is used by logged-out users;
                                         // the emailed code is the credential.
                                         "/api/v1/auth/send-forgot-password-code",
                                         "/api/v1/auth/verify-forgot-password-code",
                                         "/api/v1/auth/reset-password",
                                         "/api/v1/auth/internal/**",
                                         "/actuator/health").permitAll()
                        // Runtime log-level viewing/changing is an ops-admin capability, not
                        // something any authenticated user should have (previously fell through
                        // to the generic .anyRequest().authenticated() rule below).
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
