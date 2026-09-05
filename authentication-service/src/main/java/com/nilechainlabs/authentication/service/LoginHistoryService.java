package com.nilechainlabs.authentication.service;

import com.nilechainlabs.authentication.model.login_history;
import com.nilechainlabs.authentication.repository.login_history_repository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.UUID;

/** Records and serves the authentication event log (see login_history event constants). */
@Slf4j
@Service
@RequiredArgsConstructor
public class LoginHistoryService {

    private final login_history_repository historyRepository;

    public void record(UUID userId, String email, String eventType, String detail,
                       String ipAddress, String userAgent) {
        try {
            historyRepository.save(login_history.builder()
                    .userId(userId)
                    .email(email)
                    .eventType(eventType)
                    .detail(detail)
                    .ipAddress(ipAddress)
                    .userAgent(userAgent != null && userAgent.length() > 512
                            ? userAgent.substring(0, 512) : userAgent)
                    .build());
        } catch (Exception e) {
            // The security log must never break the login path itself.
            log.error("Failed to record login-history event {} for {}: {}", eventType, email, e.getMessage());
        }
    }

    public Page<login_history> historyForUser(UUID userId, int page, int size) {
        return historyRepository.findByUserIdOrderByCreatedAtDesc(
                userId, PageRequest.of(page, Math.min(size, 100)));
    }

    /** TSK-176: full, unpaged history for export — a user's login events are naturally bounded
     *  (never realistically large enough to need server-side/async generation). */
    public java.util.List<login_history> exportForUser(UUID userId) {
        return historyRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    /** Failed logins for an email within the sliding lockout window. */
    public long recentFailedAttempts(String email, LocalDateTime since) {
        return historyRepository.countByEmailAndEventTypeAndCreatedAtAfter(
                email, login_history.LOGIN_FAILED, since);
    }
}
