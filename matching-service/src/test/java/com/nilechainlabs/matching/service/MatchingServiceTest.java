package com.nilechainlabs.matching.service;

import com.nilechainlabs.matching.dto.MatchingSearchRequest;
import com.nilechainlabs.matching.dto.MatchingSearchResponse;
import com.nilechainlabs.matching.model.cell_search_projection;
import com.nilechainlabs.matching.model.matching_configuration;
import com.nilechainlabs.matching.repository.cell_search_projection_repository;
import com.nilechainlabs.matching.repository.matching_configuration_repository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MatchingServiceTest {

    @Mock
    private cell_search_projection_repository projectionRepository;
    @Mock
    private matching_configuration_repository configRepository;

    @InjectMocks
    private MatchingService matchingService;

    private matching_configuration defaultCfg() {
        return matching_configuration.builder()
                .configVersion("1.0")
                .initialRadiusKm(5.0)
                .expansionRadiusKm(10.0)
                .maxRadiusKm(20.0)
                .topN(3)
                .distanceWeight(0.70)
                .dayWeight(0.15)
                .timeWeight(0.10)
                .capacityWeight(0.05)
                .active(true)
                .build();
    }

    @Test
    void progressiveSearch_stopsAtInitialRadiusWhenTopNSatisfied() {
        when(configRepository.findFirstByActiveTrueOrderByUpdatedAtDesc()).thenReturn(Optional.of(defaultCfg()));
        // User at (0.3476, 32.5825) - Kampala center
        List<cell_search_projection> cells = List.of(
                cell(UUID.randomUUID(), "Close 1", 0.3500, 32.5830, "PUBLIC", 10, 2, "SUNDAY"),
                cell(UUID.randomUUID(), "Close 2", 0.3550, 32.5850, "PRIVATE", 10, 3, "WEDNESDAY"),
                cell(UUID.randomUUID(), "Close 3", 0.3600, 32.5900, "PUBLIC", 10, 4, "SUNDAY"),
                cell(UUID.randomUUID(), "Far 12km", 0.4500, 32.5825, "PUBLIC", 10, 1, "SUNDAY")
        );
        when(projectionRepository.findByStatusAndAcceptingMembersTrue("ACTIVE")).thenReturn(cells);

        MatchingSearchRequest req = new MatchingSearchRequest();
        req.setLatitude(0.3476);
        req.setLongitude(32.5825);
        req.setPreferredDay("SUNDAY");

        MatchingSearchResponse res = matchingService.search(req);

        assertThat(res.getSearchRadiusKm()).isEqualTo(5.0);
        assertThat(res.getRecommendations()).hasSize(3);
        assertThat(res.getRecommendations().get(0).getCellName()).isEqualTo("Close 1");
        // Private cell hides exact coordinates
        assertThat(res.getRecommendations().stream()
                .filter(r -> r.getCellName().equals("Close 2"))
                .findFirst().orElseThrow().getLatitude()).isNull();
    }

    @Test
    void progressiveSearch_expandsTo10KmWhenInitialHasFewerThanTopN() {
        when(configRepository.findFirstByActiveTrueOrderByUpdatedAtDesc()).thenReturn(Optional.of(defaultCfg()));
        List<cell_search_projection> cells = List.of(
                cell(UUID.randomUUID(), "Close 1", 0.3500, 32.5830, "PUBLIC", 10, 2, "SUNDAY"),
                cell(UUID.randomUUID(), "Mid 8km", 0.4200, 32.5825, "PUBLIC", 10, 2, "SUNDAY"),
                cell(UUID.randomUUID(), "Mid 9km", 0.4280, 32.5825, "PUBLIC", 10, 2, "SUNDAY")
        );
        when(projectionRepository.findByStatusAndAcceptingMembersTrue("ACTIVE")).thenReturn(cells);

        MatchingSearchRequest req = new MatchingSearchRequest();
        req.setLatitude(0.3476);
        req.setLongitude(32.5825);

        MatchingSearchResponse res = matchingService.search(req);

        assertThat(res.getSearchRadiusKm()).isEqualTo(10.0);
        assertThat(res.getRecommendations()).hasSize(3);
    }

    @Test
    void hardEligibility_excludesFullCellsAndCellsWithoutCoordinates() {
        when(configRepository.findFirstByActiveTrueOrderByUpdatedAtDesc()).thenReturn(Optional.of(defaultCfg()));
        cell_search_projection fullCell = cell(UUID.randomUUID(), "Full Cell", 0.3480, 32.5826, "PUBLIC", 5, 5, "SUNDAY");
        cell_search_projection noLocCell = cell(UUID.randomUUID(), "No Loc", 0.0, 0.0, "PUBLIC", 10, 0, "SUNDAY");
        noLocCell.setLatitude(null);
        noLocCell.setLongitude(null);
        cell_search_projection eligible = cell(UUID.randomUUID(), "Eligible", 0.3500, 32.5830, "PUBLIC", 10, 2, "SUNDAY");

        when(projectionRepository.findByStatusAndAcceptingMembersTrue("ACTIVE"))
                .thenReturn(List.of(fullCell, noLocCell, eligible));

        MatchingSearchRequest req = new MatchingSearchRequest();
        req.setLatitude(0.3476);
        req.setLongitude(32.5825);

        MatchingSearchResponse res = matchingService.search(req);

        assertThat(res.getTotalEligible()).isEqualTo(1);
        assertThat(res.getRecommendations()).extracting("cellName").containsExactly("Eligible");
    }

    private cell_search_projection cell(
            UUID id, String name, double lat, double lng, String locType,
            int capacity, int members, String day) {
        return cell_search_projection.builder()
                .cellId(id)
                .cellName(name)
                .latitude(BigDecimal.valueOf(lat))
                .longitude(BigDecimal.valueOf(lng))
                .locationType(locType)
                .status("ACTIVE")
                .acceptingMembers(true)
                .capacity(capacity)
                .currentMemberCount(members)
                .meetingDay(day)
                .meetingStartTime(LocalTime.of(18, 0))
                .meetingEndTime(LocalTime.of(20, 0))
                .updatedAt(Instant.now())
                .build();
    }
}
