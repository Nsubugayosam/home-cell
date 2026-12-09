package com.nilechainlabs.matching.service;

import com.nilechainlabs.matching.dto.CellMatchResponse;
import com.nilechainlabs.matching.dto.MatchingSearchRequest;
import com.nilechainlabs.matching.dto.MatchingSearchResponse;
import com.nilechainlabs.matching.model.cell_search_projection;
import com.nilechainlabs.matching.model.matching_configuration;
import com.nilechainlabs.matching.repository.cell_search_projection_repository;
import com.nilechainlabs.matching.repository.matching_configuration_repository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Geographic matching and deterministic ranking engine (Document 2 - MCAES).
 * Produces recommendations only — never creates or assigns memberships.
 */
@Service
@RequiredArgsConstructor
public class MatchingService {

    private static final double EARTH_RADIUS_METERS = 6_371_000.0;

    private final cell_search_projection_repository projectionRepository;
    private final matching_configuration_repository configRepository;

    public MatchingSearchResponse search(MatchingSearchRequest request) {
        matching_configuration cfg = configRepository.findFirstByActiveTrueOrderByUpdatedAtDesc()
                .orElseGet(this::defaultConfig);

        int topN = request.getLimit() != null ? request.getLimit() : cfg.getTopN();
        List<cell_search_projection> activeAccepting = projectionRepository.findByStatusAndAcceptingMembersTrue("ACTIVE");

        List<Double> radiusTiers = request.getRadiusKm() != null
                ? List.of(Math.min(request.getRadiusKm(), cfg.getMaxRadiusKm()))
                : List.of(cfg.getInitialRadiusKm(), cfg.getExpansionRadiusKm(), cfg.getMaxRadiusKm());

        double usedRadiusKm = radiusTiers.get(radiusTiers.size() - 1);
        List<ScoredCell> eligible = List.of();

        for (double tierRadiusKm : radiusTiers) {
            usedRadiusKm = tierRadiusKm;
            eligible = evaluateTier(activeAccepting, request, tierRadiusKm, cfg);
            if (eligible.size() >= topN) {
                break;
            }
        }

        List<CellMatchResponse> recommendations = eligible.stream()
                .sorted(Comparator
                        .comparingDouble(ScoredCell::overallScore).reversed()
                        .thenComparingLong(ScoredCell::distanceMeters)
                        .thenComparing(Comparator.comparingDouble(ScoredCell::meetingCompatibility).reversed())
                        .thenComparing(Comparator.comparingInt(ScoredCell::availableSpots).reversed())
                        .thenComparing(sc -> sc.projection().getCellId()))
                .limit(topN)
                .map(this::toMatchResponse)
                .toList();

        return MatchingSearchResponse.builder()
                .algorithmVersion(cfg.getConfigVersion())
                .searchRadiusKm(usedRadiusKm)
                .totalEligible(eligible.size())
                .recommendations(recommendations)
                .build();
    }

    private List<ScoredCell> evaluateTier(
            List<cell_search_projection> candidates,
            MatchingSearchRequest request,
            double radiusKm,
            matching_configuration cfg) {

        List<ScoredCell> results = new ArrayList<>();
        double maxDistanceMeters = radiusKm * 1000.0;

        for (cell_search_projection c : candidates) {
            if (c.getLatitude() == null || c.getLongitude() == null) {
                continue;
            }
            int capacity = c.getCapacity() != null ? c.getCapacity() : 0;
            int current = c.getCurrentMemberCount() != null ? c.getCurrentMemberCount() : 0;
            int available = capacity - current;
            if (available <= 0) {
                continue;
            }

            double distanceMetersExact = haversineMeters(
                    request.getLatitude(), request.getLongitude(),
                    c.getLatitude().doubleValue(), c.getLongitude().doubleValue());
            if (distanceMetersExact > maxDistanceMeters) {
                continue;
            }

            double distanceScore = clamp(1.0 - (distanceMetersExact / maxDistanceMeters), 0.0, 1.0);
            double dayScore = scoreDay(request.getPreferredDay(), c.getMeetingDay());
            double timeScore = scoreTime(request.getPreferredTime(), c.getMeetingStartTime(), c.getMeetingEndTime());
            double capacityScore = clamp((double) available / capacity, 0.0, 1.0);

            double overallScore = distanceScore * cfg.getDistanceWeight()
                    + dayScore * cfg.getDayWeight()
                    + timeScore * cfg.getTimeWeight()
                    + capacityScore * cfg.getCapacityWeight();

            results.add(new ScoredCell(
                    c,
                    Math.round(distanceMetersExact),
                    Math.round((distanceMetersExact / 1000.0) * 100.0) / 100.0,
                    available,
                    dayScore + timeScore,
                    Math.round(overallScore * 10_000.0) / 10_000.0));
        }
        return results;
    }

    private CellMatchResponse toMatchResponse(ScoredCell sc) {
        cell_search_projection c = sc.projection();
        boolean exposeCoords = "PUBLIC".equalsIgnoreCase(c.getLocationType());

        return CellMatchResponse.builder()
                .cellId(c.getCellId())
                .cellName(c.getCellName())
                .locationType(c.getLocationType())
                .latitude(exposeCoords ? c.getLatitude() : null)
                .longitude(exposeCoords ? c.getLongitude() : null)
                .distanceMeters(sc.distanceMeters())
                .distanceKm(sc.distanceKm())
                .availableSpots(sc.availableSpots())
                .capacity(c.getCapacity())
                .meetingDay(c.getMeetingDay())
                .meetingStartTime(c.getMeetingStartTime())
                .meetingEndTime(c.getMeetingEndTime())
                .overallScore(sc.overallScore())
                .build();
    }

    static double haversineMeters(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.asin(Math.min(1.0, Math.sqrt(a)));
        return EARTH_RADIUS_METERS * c;
    }

    private double scoreDay(String preferredDay, String cellDay) {
        if (preferredDay == null || preferredDay.isBlank()) {
            return 0.5;
        }
        if (cellDay == null || cellDay.isBlank()) {
            return 0.0;
        }
        return preferredDay.trim().toUpperCase(Locale.ROOT)
                .equals(cellDay.trim().toUpperCase(Locale.ROOT)) ? 1.0 : 0.0;
    }

    private double scoreTime(LocalTime preferredTime, LocalTime start, LocalTime end) {
        if (preferredTime == null) {
            return 0.5;
        }
        if (start == null) {
            return 0.0;
        }
        LocalTime effectiveEnd = end != null ? end : start.plusHours(2);
        if (!preferredTime.isBefore(start) && !preferredTime.isAfter(effectiveEnd)) {
            return 1.0;
        }
        long diffMinutes = Math.abs(Duration.between(preferredTime, start).toMinutes());
        return diffMinutes <= 60 ? 0.5 : 0.0;
    }

    private double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private matching_configuration defaultConfig() {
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

    private record ScoredCell(
            cell_search_projection projection,
            long distanceMeters,
            double distanceKm,
            int availableSpots,
            double meetingCompatibility,
            double overallScore) {
    }
}
