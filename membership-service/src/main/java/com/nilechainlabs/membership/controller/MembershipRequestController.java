package com.nilechainlabs.membership.controller;

import com.nilechainlabs.membership.dto.MembershipDecisionRequest;
import com.nilechainlabs.membership.dto.MembershipRequestCreateRequest;
import com.nilechainlabs.membership.dto.MembershipRequestResponse;
import com.nilechainlabs.membership.service.MembershipService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/membership-requests")
@RequiredArgsConstructor
public class MembershipRequestController {

    private final MembershipService membershipService;

    @PostMapping
    @PreAuthorize("hasAuthority('MEMBERSHIP:REQUEST')")
    public ResponseEntity<MembershipRequestResponse> create(
            @Valid @RequestBody MembershipRequestCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(membershipService.createRequest(request));
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('MEMBERSHIP:VIEW', 'MEMBERSHIP:VIEW_OWN')")
    public ResponseEntity<Map<String, Object>> list(
            @RequestParam(required = false) UUID userId,
            @RequestParam(required = false) UUID cellId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(membershipService.listRequests(userId, cellId, status, page, size));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('MEMBERSHIP:VIEW', 'MEMBERSHIP:VIEW_OWN')")
    public ResponseEntity<MembershipRequestResponse> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(membershipService.getRequest(id));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAuthority('MEMBERSHIP:APPROVE')")
    public ResponseEntity<MembershipRequestResponse> approve(
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) MembershipDecisionRequest decision) {
        return ResponseEntity.ok(membershipService.approveRequest(id, decision));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAuthority('MEMBERSHIP:REJECT')")
    public ResponseEntity<MembershipRequestResponse> reject(
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) MembershipDecisionRequest decision) {
        return ResponseEntity.ok(membershipService.rejectRequest(id, decision));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyAuthority('MEMBERSHIP:REQUEST', 'MEMBERSHIP:REJECT')")
    public ResponseEntity<MembershipRequestResponse> cancel(
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) MembershipDecisionRequest decision) {
        return ResponseEntity.ok(membershipService.cancelRequest(id, decision));
    }
}
