package com.nilechainlabs.audit.service;

import com.nilechainlabs.audit.model.audit_events;
import com.nilechainlabs.audit.repository.audit_events_repository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuditServiceTest {

    @Mock
    private audit_events_repository auditEventsRepository;

    @InjectMocks
    private AuditService auditService;

    @Test
    void record_persistsNewEventAndDeduplicatesRepeatedEventId() {
        when(auditEventsRepository.existsByEventId("evt-1")).thenReturn(false).thenReturn(true);

        auditService.record("evt-1", "MembershipApprovedEvent", "church.membership.events",
                "membership-service", "mem-1", "user-1", "corr-1", Instant.now(), "{}");
        auditService.record("evt-1", "MembershipApprovedEvent", "church.membership.events",
                "membership-service", "mem-1", "user-1", "corr-1", Instant.now(), "{}");

        verify(auditEventsRepository, times(1)).save(any(audit_events.class));
    }
}
