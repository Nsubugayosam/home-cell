package com.nilechainlabs.membership.service;

import com.nilechainlabs.membership.dto.*;
import com.nilechainlabs.membership.exception.BusinessException;
import com.nilechainlabs.membership.exception.ConflictException;
import com.nilechainlabs.membership.exception.ForbiddenException;
import com.nilechainlabs.membership.kafka.EventPublisher;
import com.nilechainlabs.membership.kafka.KafkaTopicConstants;
import com.nilechainlabs.membership.model.*;
import com.nilechainlabs.membership.repository.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MembershipServiceTest {

    @Mock
    private membership_requests_repository membershipRequestsRepository;
    @Mock
    private memberships_repository membershipsRepository;
    @Mock
    private membership_history_repository membershipHistoryRepository;
    @Mock
    private cell_transfer_requests_repository cellTransferRequestsRepository;
    @Mock
    private cell_status_projection_repository cellStatusProjectionRepository;
    @Mock
    private EventPublisher eventPublisher;

    @InjectMocks
    private MembershipService membershipService;

    private UUID actorId;
    private UUID cellId;

    @BeforeEach
    void setUp() {
        actorId = UUID.randomUUID();
        cellId = UUID.randomUUID();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(UUID userId, String... authorities) {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "HS512")
                .subject("user@example.com")
                .claim("userId", userId.toString())
                .build();
        List<SimpleGrantedAuthority> granted = java.util.Arrays.stream(authorities)
                .map(SimpleGrantedAuthority::new)
                .toList();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, granted));
    }

    @Test
    void createRequest_succeedsAndPublishesEvent() {
        authenticateAs(actorId, "MEMBERSHIP:REQUEST");
        when(cellStatusProjectionRepository.findById(cellId)).thenReturn(Optional.of(
                cell_status_projection.builder().cellId(cellId).status("ACTIVE").acceptingMembers(true).capacity(10).build()));
        when(membershipsRepository.countByCellIdAndStatus(cellId, "ACTIVE")).thenReturn(2L);
        when(membershipRequestsRepository.existsByUserIdAndCellIdAndStatus(actorId, cellId, "PENDING")).thenReturn(false);
        when(membershipsRepository.findByUserIdAndStatus(actorId, "ACTIVE")).thenReturn(Optional.empty());
        when(membershipRequestsRepository.save(any())).thenAnswer(inv -> {
            membership_requests r = inv.getArgument(0);
            r.setId(UUID.randomUUID());
            r.setCreatedAt(Instant.now());
            return r;
        });

        MembershipRequestCreateRequest req = new MembershipRequestCreateRequest();
        req.setCellId(cellId);
        req.setReason("Lives nearby");

        MembershipRequestResponse res = membershipService.createRequest(req);

        assertThat(res.getStatus()).isEqualTo("PENDING");
        assertThat(res.getUserId()).isEqualTo(actorId);
        assertThat(res.getCellId()).isEqualTo(cellId);
        verify(eventPublisher).publish(eq(KafkaTopicConstants.MEMBERSHIP_EVENTS), any(), any());
    }

    @Test
    void createRequest_rejectsDuplicatePendingRequest() {
        authenticateAs(actorId, "MEMBERSHIP:REQUEST");
        when(cellStatusProjectionRepository.findById(cellId)).thenReturn(Optional.empty());
        when(membershipRequestsRepository.existsByUserIdAndCellIdAndStatus(actorId, cellId, "PENDING")).thenReturn(true);

        MembershipRequestCreateRequest req = new MembershipRequestCreateRequest();
        req.setCellId(cellId);

        assertThatThrownBy(() -> membershipService.createRequest(req))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("pending membership request");
    }

    @Test
    void createRequest_rejectsInactiveCellFromProjection() {
        authenticateAs(actorId, "MEMBERSHIP:REQUEST");
        when(cellStatusProjectionRepository.findById(cellId)).thenReturn(Optional.of(
                cell_status_projection.builder().cellId(cellId).status("INACTIVE").acceptingMembers(false).build()));

        MembershipRequestCreateRequest req = new MembershipRequestCreateRequest();
        req.setCellId(cellId);

        assertThatThrownBy(() -> membershipService.createRequest(req))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("not active");
    }

    @Test
    void approveRequest_createsActiveMembershipAndHistory() {
        UUID reviewerId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        authenticateAs(reviewerId, "MEMBERSHIP:APPROVE");

        membership_requests pending = membership_requests.builder()
                .id(requestId).userId(actorId).cellId(cellId).status("PENDING").createdAt(Instant.now()).build();
        when(membershipRequestsRepository.findById(requestId)).thenReturn(Optional.of(pending));
        when(cellStatusProjectionRepository.findById(cellId)).thenReturn(Optional.empty());
        when(membershipsRepository.existsByUserIdAndStatus(actorId, "ACTIVE")).thenReturn(false);
        when(membershipsRepository.save(any())).thenAnswer(inv -> {
            memberships m = inv.getArgument(0);
            m.setId(UUID.randomUUID());
            m.setCreatedAt(Instant.now());
            return m;
        });

        MembershipRequestResponse res = membershipService.approveRequest(requestId, null);

        assertThat(res.getStatus()).isEqualTo("APPROVED");
        assertThat(res.getReviewedBy()).isEqualTo(reviewerId);
        verify(membershipsRepository).save(any(memberships.class));
        verify(membershipHistoryRepository).save(any(membership_history.class));
        verify(eventPublisher).publish(eq(KafkaTopicConstants.MEMBERSHIP_EVENTS), any(), any());
    }

    @Test
    void transferMembership_endsOldAndCreatesNewActiveMembership() {
        UUID adminId = UUID.randomUUID();
        UUID membershipId = UUID.randomUUID();
        UUID targetCellId = UUID.randomUUID();
        authenticateAs(adminId, "MEMBERSHIP:TRANSFER");

        memberships active = memberships.builder()
                .id(membershipId).userId(actorId).cellId(cellId).status("ACTIVE")
                .joinedAt(Instant.now()).createdAt(Instant.now()).build();
        when(membershipsRepository.findById(membershipId)).thenReturn(Optional.of(active));
        when(cellStatusProjectionRepository.findById(targetCellId)).thenReturn(Optional.empty());
        when(membershipsRepository.save(any())).thenAnswer(inv -> {
            memberships m = inv.getArgument(0);
            if (m.getId() == null) {
                m.setId(UUID.randomUUID());
                m.setCreatedAt(Instant.now());
            }
            return m;
        });
        when(cellTransferRequestsRepository.save(any())).thenAnswer(inv -> {
            cell_transfer_requests t = inv.getArgument(0);
            t.setId(UUID.randomUUID());
            return t;
        });

        MembershipTransferRequest req = new MembershipTransferRequest();
        req.setTargetCellId(targetCellId);
        req.setReason("Relocated");

        MembershipResponse res = membershipService.transferMembership(membershipId, req);

        assertThat(res.getCellId()).isEqualTo(targetCellId);
        assertThat(res.getStatus()).isEqualTo("ACTIVE");
        assertThat(active.getStatus()).isEqualTo("ENDED");
        verify(membershipHistoryRepository, times(2)).save(any(membership_history.class));
        verify(cellTransferRequestsRepository).save(any(cell_transfer_requests.class));
        verify(eventPublisher).publish(eq(KafkaTopicConstants.MEMBERSHIP_EVENTS), any(), any());
    }

    @Test
    void getMembership_enforcesOwnershipWhenOnlyViewOwnAuthority() {
        UUID otherUserId = UUID.randomUUID();
        UUID membershipId = UUID.randomUUID();
        authenticateAs(actorId, "MEMBERSHIP:VIEW_OWN");

        memberships otherMembership = memberships.builder()
                .id(membershipId).userId(otherUserId).cellId(cellId).status("ACTIVE").build();
        when(membershipsRepository.findById(membershipId)).thenReturn(Optional.of(otherMembership));

        assertThatThrownBy(() -> membershipService.getMembership(membershipId))
                .isInstanceOf(ForbiddenException.class);
    }
}
