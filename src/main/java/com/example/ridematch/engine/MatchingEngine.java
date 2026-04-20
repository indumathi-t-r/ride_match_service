package com.example.ridematch.engine;

import com.example.ridematch.state.DriverLocationState;
import com.example.ridematch.state.DriverStateManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Core proximity-matching engine.
 *
 * Algorithm:
 *  1. Snapshot all available drivers from DriverStateManager (O(n) scan, lock-free).
 *  2. Compute Haversine distance from rider pickup to each driver.
 *  3. Filter by radius, sort by ascending distance.
 *  4. Walk sorted list, attempting CAS claim on each driver.
 *     - If claim succeeds → return that driver.
 *     - If another thread claimed the driver first → try the next candidate.
 *  5. If no driver can be claimed → return empty.
 *
 * Concurrency guarantee:
 *  Multiple threads may run matchDriver() simultaneously for different riders.
 *  The CAS on AtomicBoolean ensures exactly one thread claims a given driver
 *  even under full concurrent load, with zero explicit locking in the hot path.
 *
 * Latency target:
 *  For N=1000 available drivers the distance scan is O(N) pure math; expected
 *  wall-clock well under 5 ms on modern hardware.  The DB write happens after
 *  the claim, keeping the match decision path in-memory.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MatchingEngine {

    private final DriverStateManager driverStateManager;

    @Value("${ride-match.matching.radius-km:5.0}")
    private double radiusKm;

    @Value("${ride-match.matching.max-candidates:10}")
    private int maxCandidates;

    /** Earth radius in kilometres for Haversine. */
    private static final double EARTH_RADIUS_KM = 6371.0;

    // -------------------------------------------------------------------------
    // Public API
    // -------------------------------------------------------------------------

    /**
     * Attempt to find and atomically claim the nearest available driver
     * within the configured radius.
     *
     * @param pickupLat Rider pickup latitude
     * @param pickupLng Rider pickup longitude
     * @return Claimed DriverLocationState, or empty if no driver available.
     */
    public Optional<DriverLocationState> matchDriver(double pickupLat, double pickupLng) {
        long start = System.currentTimeMillis();

        // 1. Collect candidates sorted by distance, filtered by radius
        List<ScoredDriver> candidates = buildCandidateList(pickupLat, pickupLng);

        log.debug("match candidates within {} km: {}", radiusKm, candidates.size());

        // 2. Try to atomically claim the closest available driver
        for (ScoredDriver scored : candidates) {
            boolean claimed = driverStateManager.tryClaimDriver(scored.state.getDriverId());
            if (claimed) {
                long elapsed = System.currentTimeMillis() - start;
                log.info("Driver {} claimed for pickup ({},{}) in {} ms",
                    scored.state.getDriverId(), pickupLat, pickupLng, elapsed);
                return Optional.of(scored.state);
            }
            // Driver was claimed by another thread between the scan and the CAS → try next
            log.debug("Driver {} claimed by concurrent request, trying next", scored.state.getDriverId());
        }

        long elapsed = System.currentTimeMillis() - start;
        log.info("No available driver within {} km for ({},{}) in {} ms",
            radiusKm, pickupLat, pickupLng, elapsed);
        return Optional.empty();
    }

    /**
     * Compute the distance (km) from a pickup point to a driver location.
     * Exposed publicly for use in tests and response enrichment.
     */
    public double computeDistanceKm(double lat1, double lng1, double lat2, double lng2) {
        return haversine(lat1, lng1, lat2, lng2);
    }

    // -------------------------------------------------------------------------
    // Internals
    // -------------------------------------------------------------------------

    private List<ScoredDriver> buildCandidateList(double pickupLat, double pickupLng) {
        List<ScoredDriver> result = new ArrayList<>();

        for (DriverLocationState state : driverStateManager.getAllDrivers()) {
            if (!state.isAvailable()) {
                continue; // fast-path skip (reads AtomicBoolean, no lock)
            }

            double dist = haversine(pickupLat, pickupLng,
                                    state.getLatitude(), state.getLongitude());

            if (dist <= radiusKm) {
                result.add(new ScoredDriver(state, dist));
            }
        }

        // Sort ascending by distance; limit to maxCandidates to bound CAS attempts
        result.sort(Comparator.comparingDouble(s -> s.distanceKm));
        if (result.size() > maxCandidates) {
            result = result.subList(0, maxCandidates);
        }
        return result;
    }

    /**
     * Haversine formula — returns great-circle distance in kilometres.
     */
    private double haversine(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                 + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                 * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_KM * c;
    }

    // -------------------------------------------------------------------------
    // Inner record
    // -------------------------------------------------------------------------

    private record ScoredDriver(DriverLocationState state, double distanceKm) {}
}
