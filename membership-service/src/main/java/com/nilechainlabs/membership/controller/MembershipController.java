package com.nilechainlabs.membership.controller;

import com.nilechainlabs.membership.dto.MembershipDecisionRequest;
import com.nilechainlabs.membership.dto.MembershipHistoryResponse;
import com.nilechainlabs.membership.dto.MembershipResponse;
import com.nilechainlabs.membership.dto.MembershipTransferRequest;
import com.nilechainlabs.membership.service.MembershipService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/memberships")
@RequiredArgsConstructor
public class MembershipController {

    private final MembershipService membershipService;

    @GetMapping
    @PreAuthorize("hasAnyAuthority('MEMBERSHIP:VIEW', 'MEMBERSHIP:VIEW_OWN')")
    public ResponseEntity<Map<String, Object>> list(
            @RequestParam(required = false) UUID userId,
            @RequestParam(required = false) UUID cellId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(membershipService.listMemberships(userId, cellId, status, page, size));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('MEMBERSHIP:VIEW', 'MEMBERSHIP:VIEW_OWN')")
    public ResponseEntity<MembershipResponse> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(membershipService.getMembership(id));
    }

    @PostMapping("/{id}/transfer")
    @PreAuthorize("hasAuthority('MEMBERSHIP:TRANSFER')")
    public ResponseEntity<MembershipResponse> transfer(
            @PathVariable UUID id,
            @Valid @RequestBody MembershipTransferRequest request) {
        return ResponseEntity.ok(membershipService.transferMembership(id, request));
    }

    @PostMapping("/{id}/end")
    @PreAuthorize("hasAnyAuthority('MEMBERSHIP:APPROVE', 'MEMBERSHIP:TRANSFER', 'MEMBERSHIP:REQUEST')")
    public ResponseEntity<MembershipResponse> end(
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) MembershipDecisionRequest decision) {
        return ResponseEntity.ok(membershipService.endMembership(id, decision));
    }

    @GetMapping("/{id}/history")
    @PreAuthorize("hasAnyAuthority('MEMBERSHIP:VIEW', 'MEMBERSHIP:VIEW_OWN')")
    public ResponseEntity<List<MembershipHistoryResponse>> history(@PathVariable UUID id) {
        return ResponseEntity.ok(membershipService.getHistory(id));
    }
}
