package com.nilechainlabs.notification.service;

import com.nilechainlabs.notification.dto.NotificationResponse;
import com.nilechainlabs.notification.model.notifications;
import com.nilechainlabs.notification.repository.notification_deliveries_repository;
import com.nilechainlabs.notification.repository.notification_templates_repository;
import com.nilechainlabs.notification.repository.notifications_repository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    private notifications_repository notificationsRepository;
    @Mock
    private notification_deliveries_repository deliveriesRepository;
    @Mock
    private notification_templates_repository templatesRepository;
    @Mock
    private SseEmitterRegistry sseEmitterRegistry;

    @InjectMocks
    private NotificationService notificationService;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(UUID userId) {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "HS512")
                .subject("user@example.com")
                .claim("userId", userId.toString())
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("NOTIFICATION:VIEW_OWN"))));
    }

    @Test
    void createAndDispatch_persistsNotificationDeliveryAndPushesSse() {
        UUID userId = UUID.randomUUID();
        UUID refId = UUID.randomUUID();
        when(templatesRepository.findByTemplateKeyAndActiveTrue("MembershipApprovedEvent")).thenReturn(Optional.empty());
        when(notificationsRepository.save(any())).thenAnswer(inv -> {
            notifications n = inv.getArgument(0);
            n.setId(UUID.randomUUID());
            n.setCreatedAt(Instant.now());
            return n;
        });

        NotificationResponse res = notificationService.createAndDispatch(
                userId, "MembershipApprovedEvent", "Approved", "Welcome!", refId);

        assertThat(res.getStatus()).isEqualTo("UNREAD");
        assertThat(res.getTitle()).isEqualTo("Approved");
        verify(deliveriesRepository).save(any());
        verify(sseEmitterRegistry).push(eq(userId), any(NotificationResponse.class));
    }

    @Test
    void markRead_rejectsOtherUsersNotification() {
        UUID callerId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID notifId = UUID.randomUUID();
        authenticateAs(callerId);

        when(notificationsRepository.findById(notifId)).thenReturn(Optional.of(
                notifications.builder().id(notifId).userId(ownerId).status("UNREAD").build()));

        assertThatThrownBy(() -> notificationService.markRead(notifId))
                .isInstanceOf(ResponseStatusException.class);
    }
}
