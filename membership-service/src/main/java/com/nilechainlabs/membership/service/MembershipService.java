package com.nilechainlabs.membership.service;

import com.nilechainlabs.membership.dto.*;
import com.nilechainlabs.membership.events.*;
import com.nilechainlabs.membership.exception.BusinessException;
import com.nilechainlabs.membership.exception.ConflictException;
import com.nilechainlabs.membership.exception.ForbiddenException;
import com.nilechainlabs.membership.exception.ResourceNotFoundException;
import com.nilechainlabs.membership.kafka.EventPublisher;
import com.nilechainlabs.membership.kafka.KafkaTopicConstants;
import com.nilechainlabs.membership.model.*;
import com.nilechainlabs.membership.repository.*;
import com.nilechainlabs.membership.security.RequestContext;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MembershipService {

    private final membership_requests_repository membershipRequestsRepository;
    private final memberships_repository membershipsRepository;
    private final membership_history_repository membershipHistoryRepository;
    private final cell_transfer_requests_repository cellTransferRequestsRepository;
    private final cell_status_projection_repository cellStatusProjectionRepository;
    private final EventPublisher eventPublisher;

    // ── Membership Requests ──────────────────────────────────────────────────

    @Transactional
    public MembershipRequestResponse createRequest(MembershipRequestCreateRequest request) {
        UUID actorId = RequestContext.getRequiredUserId();
        UUID cellId = request.getCellId();

        validateCellEligibility(cellId);

        if (membershipRequestsRepository.existsByUserIdAndCellIdAndStatus(actorId, cellId, "PENDING")) {
            throw new ConflictException("You already have a pending membership request for this cell",
                    "DUPLICATE_MEMBERSHIP_REQUEST");
        }

        membershipsRepository.findByUserIdAndStatus(actorId, "ACTIVE").ifPresent(existing -> {
            if (existing.getCellId().equals(cellId)) {
                throw new ConflictException("You are already an active member of this cell",
                        "ALREADY_CELL_MEMBER");
            }
        });

        membership_requests saved = membershipRequestsRepository.save(membership_requests.builder()
                .userId(actorId)
                .cellId(cellId)
                .status("PENDING")
                .reason(request.getReason())
                .build());

        eventPublisher.publish(KafkaTopicConstants.MEMBERSHIP_EVENTS, saved.getId().toString(),
                MembershipRequestedEvent.builder()
                        .requestId(saved.getId())
                        .userId(saved.getUserId())
                        .cellId(saved.getCellId())
                        .occurredAt(Instant.now())
                        .build());

        return toRequestResponse(saved);
    }

    public Map<String, Object> listRequests(UUID userId, UUID cellId, String status, int page, int size) {
        UUID effectiveUserId = RequestContext.hasAuthority("MEMBERSHIP:VIEW")
                ? userId
                : RequestContext.getRequiredUserId();

        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 200),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        String normalizedStatus = (status == null || status.isBlank()) ? null : status.trim().toUpperCase();

        Page<membership_requests> result = membershipRequestsRepository.search(
                effectiveUserId, cellId, normalizedStatus, pageable);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("content", result.getContent().stream().map(this::toRequestResponse).collect(Collectors.toList()));
        response.put("page", result.getNumber());
        response.put("size", result.getSize());
        response.put("totalElements", result.getTotalElements());
        response.put("totalPages", result.getTotalPages());
        return response;
    }

    public MembershipRequestResponse getRequest(UUID id) {
        membership_requests req = findRequestOrThrow(id);
        enforceOwnershipOrView(req.getUserId());
        return toRequestResponse(req);
    }

    @Transactional
    public MembershipRequestResponse approveRequest(UUID id, MembershipDecisionRequest decision) {
        UUID reviewerId = RequestContext.getRequiredUserId();
        membership_requests req = findRequestOrThrow(id);

        if (!"PENDING".equals(req.getStatus())) {
            throw new ConflictException("Only PENDING requests can be approved", "INVALID_REQUEST_STATE");
        }

        validateCellEligibility(req.getCellId());

        if (membershipsRepository.existsByUserIdAndStatus(req.getUserId(), "ACTIVE")) {
            throw new ConflictException(
                    "User already has an active cell membership; use transfer instead",
                    "ACTIVE_MEMBERSHIP_EXISTS");
        }

        Instant now = Instant.now();
        req.setStatus("APPROVED");
        req.setReviewedBy(reviewerId);
        req.setReviewedAt(now);
        if (decision != null && decision.getReason() != null) {
            req.setReason(decision.getReason());
        }
        membershipRequestsRepository.save(req);

        memberships membership = membershipsRepository.save(memberships.builder()
                .userId(req.getUserId())
                .cellId(req.getCellId())
                .status("ACTIVE")
                .joinedAt(now)
                .build());

        membershipHistoryRepository.save(membership_history.builder()
                .membershipId(membership.getId())
                .oldStatus(null)
                .newStatus("ACTIVE")
                .changedBy(reviewerId)
                .changedAt(now)
                .reason("Membership request approved")
                .build());

        eventPublisher.publish(KafkaTopicConstants.MEMBERSHIP_EVENTS, membership.getId().toString(),
                MembershipApprovedEvent.builder()
                        .membershipId(membership.getId())
                        .requestId(req.getId())
                        .userId(membership.getUserId())
                        .cellId(membership.getCellId())
                        .status(membership.getStatus())
                        .reviewedBy(reviewerId)
                        .occurredAt(now)
                        .build());

        return toRequestResponse(req);
    }

    @Transactional
    public MembershipRequestResponse rejectRequest(UUID id, MembershipDecisionRequest decision) {
        UUID reviewerId = RequestContext.getRequiredUserId();
        membership_requests req = findRequestOrThrow(id);

        if (!"PENDING".equals(req.getStatus())) {
            throw new ConflictException("Only PENDING requests can be rejected", "INVALID_REQUEST_STATE");
        }

        Instant now = Instant.now();
        req.setStatus("REJECTED");
        req.setReviewedBy(reviewerId);
        req.setReviewedAt(now);
        if (decision != null && decision.getReason() != null) {
            req.setReason(decision.getReason());
        }
        membershipRequestsRepository.save(req);

        eventPublisher.publish(KafkaTopicConstants.MEMBERSHIP_EVENTS, req.getId().toString(),
                MembershipRejectedEvent.builder()
                        .requestId(req.getId())
                        .userId(req.getUserId())
                        .cellId(req.getCellId())
                        .reason(req.getReason())
                        .reviewedBy(reviewerId)
                        .occurredAt(now)
                        .build());

        return toRequestResponse(req);
    }

    @Transactional
    public MembershipRequestResponse cancelRequest(UUID id, MembershipDecisionRequest decision) {
        UUID actorId = RequestContext.getRequiredUserId();
        membership_requests req = findRequestOrThrow(id);

        if (!req.getUserId().equals(actorId) && !RequestContext.hasAuthority("MEMBERSHIP:REJECT")) {
            throw new ForbiddenException("You are not authorized to cancel this membership request");
        }
        if (!"PENDING".equals(req.getStatus())) {
            throw new ConflictException("Only PENDING requests can be cancelled", "INVALID_REQUEST_STATE");
        }

        Instant now = Instant.now();
        req.setStatus("CANCELLED");
        req.setReviewedBy(actorId);
        req.setReviewedAt(now);
        if (decision != null && decision.getReason() != null) {
            req.setReason(decision.getReason());
        }
        membershipRequestsRepository.save(req);

        eventPublisher.publish(KafkaTopicConstants.MEMBERSHIP_EVENTS, req.getId().toString(),
                MembershipCancelledEvent.builder()
                        .requestId(req.getId())
                        .userId(req.getUserId())
                        .cellId(req.getCellId())
                        .reason(req.getReason())
                        .occurredAt(now)
                        .build());

        return toRequestResponse(req);
    }

    // ── Memberships ──────────────────────────────────────────────────────────

    public Map<String, Object> listMemberships(UUID userId, UUID cellId, String status, int page, int size) {
        UUID effectiveUserId = RequestContext.hasAuthority("MEMBERSHIP:VIEW")
                ? userId
                : RequestContext.getRequiredUserId();

        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 200),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        String normalizedStatus = (status == null || status.isBlank()) ? null : status.trim().toUpperCase();

        Page<memberships> result = membershipsRepository.search(
                effectiveUserId, cellId, normalizedStatus, pageable);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("content", result.getContent().stream().map(this::toMembershipResponse).collect(Collectors.toList()));
        response.put("page", result.getNumber());
        response.put("size", result.getSize());
        response.put("totalElements", result.getTotalElements());
        response.put("totalPages", result.getTotalPages());
        return response;
    }

    public MembershipResponse getMembership(UUID id) {
        memberships m = findMembershipOrThrow(id);
        enforceOwnershipOrView(m.getUserId());
        return toMembershipResponse(m);
    }

    @Transactional
    public MembershipResponse transferMembership(UUID id, MembershipTransferRequest request) {
        UUID actorId = RequestContext.getRequiredUserId();
        memberships current = findMembershipOrThrow(id);

        if (!"ACTIVE".equals(current.getStatus())) {
            throw new ConflictException("Only ACTIVE memberships can be transferred", "INVALID_MEMBERSHIP_STATE");
        }
        if (current.getCellId().equals(request.getTargetCellId())) {
            throw new BusinessException("Target cell must differ from current cell",
                    HttpStatus.BAD_REQUEST, "SAME_CELL_TRANSFER");
        }

        validateCellEligibility(request.getTargetCellId());

        Instant now = Instant.now();
        UUID fromCellId = current.getCellId();

        current.setStatus("ENDED");
        current.setEndedAt(now);
        membershipsRepository.save(current);

        membershipHistoryRepository.save(membership_history.builder()
                .membershipId(current.getId())
                .oldStatus("ACTIVE")
                .newStatus("ENDED")
                .changedBy(actorId)
                .changedAt(now)
                .reason("Transferred to cell " + request.getTargetCellId())
                .build());

        memberships next = membershipsRepository.save(memberships.builder()
                .userId(current.getUserId())
                .cellId(request.getTargetCellId())
                .status("ACTIVE")
                .joinedAt(now)
                .build());

        membershipHistoryRepository.save(membership_history.builder()
                .membershipId(next.getId())
                .oldStatus(null)
                .newStatus("ACTIVE")
                .changedBy(actorId)
                .changedAt(now)
                .reason("Transferred from cell " + fromCellId)
                .build());

        cell_transfer_requests transfer = cellTransferRequestsRepository.save(cell_transfer_requests.builder()
                .membershipId(current.getId())
                .userId(current.getUserId())
                .fromCellId(fromCellId)
                .toCellId(request.getTargetCellId())
                .status("APPROVED")
                .reason(request.getReason())
                .requestedBy(actorId)
                .reviewedBy(actorId)
                .reviewedAt(now)
                .build());

        eventPublisher.publish(KafkaTopicConstants.MEMBERSHIP_EVENTS, next.getId().toString(),
                MembershipTransferredEvent.builder()
                        .transferId(transfer.getId())
                        .oldMembershipId(current.getId())
                        .newMembershipId(next.getId())
                        .userId(current.getUserId())
                        .fromCellId(fromCellId)
                        .toCellId(request.getTargetCellId())
                        .reason(request.getReason())
                        .transferredBy(actorId)
                        .occurredAt(now)
                        .build());

        return toMembershipResponse(next);
    }

    @Transactional
    public MembershipResponse endMembership(UUID id, MembershipDecisionRequest decision) {
        UUID actorId = RequestContext.getRequiredUserId();
        memberships m = findMembershipOrThrow(id);

        boolean privileged = RequestContext.hasAuthority("MEMBERSHIP:APPROVE")
                || RequestContext.hasAuthority("MEMBERSHIP:TRANSFER");
        if (!m.getUserId().equals(actorId) && !privileged) {
            throw new ForbiddenException("You are not authorized to end this membership");
        }
        if (!"ACTIVE".equals(m.getStatus())) {
            throw new ConflictException("Only ACTIVE memberships can be ended", "INVALID_MEMBERSHIP_STATE");
        }

        Instant now = Instant.now();
        String reason = decision != null ? decision.getReason() : null;
        m.setStatus("ENDED");
        m.setEndedAt(now);
        membershipsRepository.save(m);

        membershipHistoryRepository.save(membership_history.builder()
                .membershipId(m.getId())
                .oldStatus("ACTIVE")
                .newStatus("ENDED")
                .changedBy(actorId)
                .changedAt(now)
                .reason(reason)
                .build());

        eventPublisher.publish(KafkaTopicConstants.MEMBERSHIP_EVENTS, m.getId().toString(),
                MembershipEndedEvent.builder()
                        .membershipId(m.getId())
                        .userId(m.getUserId())
                        .cellId(m.getCellId())
                        .reason(reason)
                        .endedBy(actorId)
                        .occurredAt(now)
                        .build());

        return toMembershipResponse(m);
    }

    public List<MembershipHistoryResponse> getHistory(UUID membershipId) {
        memberships m = findMembershipOrThrow(membershipId);
        enforceOwnershipOrView(m.getUserId());
        return membershipHistoryRepository.findByMembershipIdOrderByChangedAtDesc(membershipId).stream()
                .map(h -> MembershipHistoryResponse.builder()
                        .id(h.getId())
                        .membershipId(h.getMembershipId())
                        .oldStatus(h.getOldStatus())
                        .newStatus(h.getNewStatus())
                        .changedBy(h.getChangedBy())
                        .changedAt(h.getChangedAt())
                        .reason(h.getReason())
                        .build())
                .collect(Collectors.toList());
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private void validateCellEligibility(UUID cellId) {
        cellStatusProjectionRepository.findById(cellId).ifPresent(proj -> {
            if (!"ACTIVE".equals(proj.getStatus())) {
                throw new BusinessException("Target cell is not active", HttpStatus.BAD_REQUEST, "CELL_NOT_ACTIVE");
            }
            if (!proj.isAcceptingMembers()) {
                throw new ConflictException("Target cell is not accepting new members", "CELL_NOT_ACCEPTING_MEMBERS");
            }
            if (proj.getCapacity() != null) {
                long activeCount = membershipsRepository.countByCellIdAndStatus(cellId, "ACTIVE");
                if (activeCount >= proj.getCapacity()) {
                    throw new ConflictException("Target cell has reached maximum capacity", "CELL_AT_CAPACITY");
                }
            }
        });
    }

    private void enforceOwnershipOrView(UUID ownerUserId) {
        if (RequestContext.hasAuthority("MEMBERSHIP:VIEW")) {
            return;
        }
        UUID actorId = RequestContext.getRequiredUserId();
        if (!ownerUserId.equals(actorId)) {
            throw new ForbiddenException("You are not authorized to view another user's membership record");
        }
    }

    private membership_requests findRequestOrThrow(UUID id) {
        return membershipRequestsRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Membership request not found: " + id));
    }

    private memberships findMembershipOrThrow(UUID id) {
        return membershipsRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Membership not found: " + id));
    }

    private MembershipRequestResponse toRequestResponse(membership_requests r) {
        return MembershipRequestResponse.builder()
                .id(r.getId())
                .userId(r.getUserId())
                .cellId(r.getCellId())
                .status(r.getStatus())
                .reason(r.getReason())
                .createdAt(r.getCreatedAt())
                .updatedAt(r.getUpdatedAt())
                .reviewedAt(r.getReviewedAt())
                .reviewedBy(r.getReviewedBy())
                .build();
    }

    private MembershipResponse toMembershipResponse(memberships m) {
        return MembershipResponse.builder()
                .id(m.getId())
                .userId(m.getUserId())
                .cellId(m.getCellId())
                .status(m.getStatus())
                .joinedAt(m.getJoinedAt())
                .endedAt(m.getEndedAt())
                .createdAt(m.getCreatedAt())
                .updatedAt(m.getUpdatedAt())
                .build();
    }
}
