package com.nilechainlabs.authentication.service;

import com.nilechainlabs.authentication.kafka.EventPublisher;
import com.nilechainlabs.authentication.model.auth_sessions;
import com.nilechainlabs.authentication.repository.auth_sessions_repository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SessionServiceTest {

    private auth_sessions_repository sessionsRepository;
    private EventPublisher eventPublisher;
    private SessionService sessionService;

    @BeforeEach
    void setUp() {
        sessionsRepository = mock(auth_sessions_repository.class);
        eventPublisher = mock(EventPublisher.class);

        sessionService = new SessionService(sessionsRepository, eventPublisher);
        ReflectionTestUtils.setField(sessionService, "maxActiveSessionsConfigured", 3);

        when(sessionsRepository.save(any(auth_sessions.class))).thenAnswer(invocation -> {
            auth_sessions value = invocation.getArgument(0);
            if (value.getId() == null) {
                value.setId(UUID.randomUUID());
            }
            return value;
        });
    }

    @Test
    void issueDoesNotRevokeWhenUnderLimit() {
        UUID userId = UUID.randomUUID();
        when(sessionsRepository.findByUserIdAndRevokedAtIsNullAndExpiresAtAfterOrderByIssuedAtDesc(eq(userId), any(LocalDateTime.class)))
                .thenReturn(List.of(activeSession(userId), activeSession(userId)));

        SessionService.IssuedSession issued = sessionService.issue(userId, "1.2.3.4", "ua");

        assertThat(issued.sessionId()).isNotNull();
        assertThat(issued.rawRefreshToken()).isNotBlank();

        verify(sessionsRepository, never()).save(argSessionRevokedForLimit());
    }

    @Test
    void issueRevokesOldestWhenAtLimit() {
        ReflectionTestUtils.setField(sessionService, "maxActiveSessionsConfigured", 2);
        UUID userId = UUID.randomUUID();
        auth_sessions newest = activeSession(userId);
        newest.setIssuedAt(LocalDateTime.now().minusMinutes(1));

        auth_sessions oldest = activeSession(userId);
        oldest.setIssuedAt(LocalDateTime.now().minusMinutes(10));

        when(sessionsRepository.findByUserIdAndRevokedAtIsNullAndExpiresAtAfterOrderByIssuedAtDesc(eq(userId), any(LocalDateTime.class)))
                .thenReturn(List.of(newest, oldest));

        sessionService.issue(userId, "1.2.3.4", "ua");

        ArgumentCaptor<auth_sessions> savedCaptor = ArgumentCaptor.forClass(auth_sessions.class);
        verify(sessionsRepository, times(2)).save(savedCaptor.capture());
        List<auth_sessions> saved = savedCaptor.getAllValues();

        auth_sessions revoked = saved.stream()
                .filter(s -> SessionService.REASON_MAX_ACTIVE_SESSIONS.equals(s.getRevokedReason()))
                .findFirst()
                .orElse(null);
        assertThat(revoked).isNotNull();
        assertThat(revoked.getId()).isEqualTo(oldest.getId());
        assertThat(revoked.getRevokedAt()).isNotNull();
    }

    @Test
    void issueUsesConfiguredMinimumOfOneWhenPropertyIsZeroOrUnset() {
        ReflectionTestUtils.setField(sessionService, "maxActiveSessionsConfigured", 0);
        UUID userId = UUID.randomUUID();
        when(sessionsRepository.findByUserIdAndRevokedAtIsNullAndExpiresAtAfterOrderByIssuedAtDesc(eq(userId), any(LocalDateTime.class)))
                .thenReturn(List.of(activeSession(userId)));

        SessionService.IssuedSession issued = sessionService.issue(userId, "1.2.3.4", "ua");

        assertThat(issued.sessionId()).isNotNull();
        verify(sessionsRepository, times(1)).save(argSessionRevokedForLimit());
    }

    private auth_sessions activeSession(UUID userId) {
        return auth_sessions.builder()
                .id(UUID.randomUUID())
                .userId(userId)
                .refreshTokenHash(UUID.randomUUID().toString().replace("-", "") + "hash")
                .expiresAt(LocalDateTime.now().plusDays(1))
                .build();
    }

    private auth_sessions argSessionRevokedForLimit() {
        return org.mockito.ArgumentMatchers.argThat(s -> s != null
                && SessionService.REASON_MAX_ACTIVE_SESSIONS.equals(s.getRevokedReason())
                && s.getRevokedAt() != null);
    }
}
