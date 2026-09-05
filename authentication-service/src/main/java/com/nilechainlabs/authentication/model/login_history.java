package com.nilechainlabs.authentication.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Immutable security log of authentication events. Backs the user-facing
 * "recent activity" screen and the failed-attempt lockout counter.
 */
@Entity
@Table(name = "login_history", schema = "identity_schema")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class login_history {

    public static final String LOGIN_SUCCESS = "LOGIN_SUCCESS";
    public static final String LOGIN_FAILED = "LOGIN_FAILED";
    public static final String OTP_FAILED = "OTP_FAILED";
    public static final String LOGOUT = "LOGOUT";
    public static final String SESSION_REVOKED = "SESSION_REVOKED";
    public static final String PASSWORD_CHANGED = "PASSWORD_CHANGED";
    public static final String PASSWORD_RESET = "PASSWORD_RESET";
    public static final String ACCOUNT_LOCKED = "ACCOUNT_LOCKED";
    public static final String USER_STATUS_CHANGED = "USER_STATUS_CHANGED";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** Null when the attempted email doesn't map to a known user. */
    private UUID userId;

    private String email;

    @Column(nullable = false, length = 40)
    private String eventType;

    private String detail;

    private String ipAddress;

    @Column(length = 512)
    private String userAgent;

    @CreationTimestamp
    private LocalDateTime createdAt;
}
