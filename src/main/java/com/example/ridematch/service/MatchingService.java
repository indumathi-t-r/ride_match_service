package com.example.ridematch.service;

import com.example.ridematch.dto.MatchResultDto;
import com.example.ridematch.dto.RideRequestDto;
import com.example.ridematch.engine.MatchingEngine;
import com.example.ridematch.entity.Trip;
import com.example.ridematch.state.DriverLocationState;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Orchestrates the full ride-matching flow:
 *  1. Persist REQUESTED trip.
 *  2. Run matching engine to find + atomically claim nearest driver.
 *  3. Persist MATCHED trip with driver assignment.
 *  4. Push MatchResultDto to rider's WebSocket topic.
 *
 * This service is intentionally thin — heavy logic lives in MatchingEngine
 * (proximity algorithm) and TripService (persistence).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MatchingService {

    private final MatchingEngine matchingEngine;
    private final TripService tripService;
    private final SimpMessagingTemplate messagingTemplate;

    private static final String MATCH_TOPIC = "/topic/ride/match/";

    /**
     * Entry point for a new ride request (called by WebSocket controller or REST).
     * Runs synchronously in the calling thread — Spring's async thread pool handles
     * concurrency at the controller layer.
     */
    public MatchResultDto processRideRequest(RideRequestDto request) {
        log.info("Processing ride request for rider={} at ({},{})",
            request.getRiderId(), request.getPickupLat(), request.getPickupLng());

        // 1. Persist trip in REQUESTED state
        Trip trip = tripService.createPendingTrip(
            request.getRiderId(),
            request.getPickupLat(), request.getPickupLng(),
            request.getDropoffLat(), request.getDropoffLng()
        );

        // 2. Run matching engine (in-memory, sub-ms claim)
        Optional<DriverLocationState> matched =
            matchingEngine.matchDriver(request.getPickupLat(), request.getPickupLng());

        MatchResultDto result;

        if (matched.isPresent()) {
            DriverLocationState driver = matched.get();

            double dist = matchingEngine.computeDistanceKm(
                request.getPickupLat(), request.getPickupLng(),
                driver.getLatitude(), driver.getLongitude()
            );

            // 3. Persist MATCHED trip (also marks driver ON_TRIP in DB)
            Trip matchedTrip = tripService.matchTrip(trip.getId(), driver.getDriverId(), dist);

            result = MatchResultDto.builder()
                .matched(true)
                .tripId(matchedTrip.getId())
                .riderId(request.getRiderId())
                .driverId(driver.getDriverId())
                .driverName(driver.getDriverName())
                .vehicleNumber(driver.getVehicleNumber())
                .driverLat(driver.getLatitude())
                .driverLng(driver.getLongitude())
                .distanceToPickupKm(dist)
                .message("Driver matched successfully")
                .build();

            log.info("Trip {} matched: rider={} driver={} dist={} km",
                matchedTrip.getId(), request.getRiderId(), driver.getDriverId(), dist);
        } else {
            result = MatchResultDto.builder()
                .matched(false)
                .tripId(trip.getId())
                .riderId(request.getRiderId())
                .message("No available driver within search radius. Please try again shortly.")
                .build();

            log.info("No match for rider={} trip={}", request.getRiderId(), trip.getId());
        }

        // 4. Push result to rider's WebSocket subscription
        pushToRider(request.getRiderId(), result);

        return result;
    }

    private void pushToRider(Long riderId, MatchResultDto result) {
        String destination = MATCH_TOPIC + riderId;
        messagingTemplate.convertAndSend(destination, result);
        log.debug("Pushed match result to {}", destination);
    }
}
