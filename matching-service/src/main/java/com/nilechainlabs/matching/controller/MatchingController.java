package com.nilechainlabs.matching.controller;

import com.nilechainlabs.matching.dto.MatchingSearchRequest;
import com.nilechainlabs.matching.dto.MatchingSearchResponse;
import com.nilechainlabs.matching.service.MatchingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalTime;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class MatchingController {

    private final MatchingService matchingService;

    @GetMapping({"/matching/nearby", "/cell-search"})
    @PreAuthorize("hasAnyAuthority('CELL:SEARCH', 'CELL:VIEW')")
    public ResponseEntity<MatchingSearchResponse> nearby(
            @RequestParam double latitude,
            @RequestParam double longitude,
            @RequestParam(required = false) Double radiusKm,
            @RequestParam(required = false) String preferredDay,
            @RequestParam(required = false) LocalTime preferredTime,
            @RequestParam(required = false) Integer limit) {
        MatchingSearchRequest request = new MatchingSearchRequest();
        request.setLatitude(latitude);
        request.setLongitude(longitude);
        request.setRadiusKm(radiusKm);
        request.setPreferredDay(preferredDay);
        request.setPreferredTime(preferredTime);
        request.setLimit(limit);
        return ResponseEntity.ok(matchingService.search(request));
    }

    @PostMapping({"/matching/search", "/cell-search"})
    @PreAuthorize("hasAnyAuthority('CELL:SEARCH', 'CELL:VIEW')")
    public ResponseEntity<MatchingSearchResponse> search(
            @Valid @RequestBody MatchingSearchRequest request) {
        return ResponseEntity.ok(matchingService.search(request));
    }
}
