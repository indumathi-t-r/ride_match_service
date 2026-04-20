package com.example.ridematch.service;

import com.example.ridematch.dto.MatchResultDto;
import com.example.ridematch.dto.RideRequestDto;
import com.example.ridematch.engine.MatchingEngine;
import com.example.ridematch.entity.Driver;
import com.example.ridematch.entity.Rider;
import com.example.ridematch.entity.Trip;
import com.example.ridematch.entity.enums.TripStatus;
import com.example.ridematch.state.DriverLocationState;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MatchingServiceTest {

    @Mock private MatchingEngine matchingEngine;
    @Mock private TripService tripService;
    @Mock private SimpMessagingTemplate messagingTemplate;

    @InjectMocks
    private MatchingService matchingService;

    private static final double PICKUP_LAT = 37.7749;
    private static final double PICKUP_LNG = -122.4194;

    @Test
    @DisplayName("Returns matched result when engine finds a driver")
    void returnsMatchedResultWhenDriverFound() {
        RideRequestDto request = RideRequestDto.builder()
            .riderId(1L).pickupLat(PICKUP_LAT).pickupLng(PICKUP_LNG).build();

        Rider rider = Rider.builder().id(1L).name("Alice Johnson").phone("+1-555-0101").build();
        Driver driver = Driver.builder().id(10L).name("Tom Harris").vehicleNumber("CA-D001")
            .latitude(37.7780).longitude(-122.4194).build();

        Trip pendingTrip = Trip.builder().id(100L).rider(rider).status(TripStatus.REQUESTED)
            .requestedAt(LocalDateTime.now()).build();
        Trip matchedTrip = Trip.builder().id(100L).rider(rider).driver(driver)
            .status(TripStatus.MATCHED).matchedAt(LocalDateTime.now()).distanceKm(0.34).build();

        DriverLocationState driverState = new DriverLocationState(
            10L, "Tom Harris", "CA-D001", 37.7780, -122.4194, true
        );

        when(tripService.createPendingTrip(eq(1L), eq(PICKUP_LAT), eq(PICKUP_LNG), any(), any()))
            .thenReturn(pendingTrip);
        when(matchingEngine.matchDriver(PICKUP_LAT, PICKUP_LNG))
            .thenReturn(Optional.of(driverState));
        when(matchingEngine.computeDistanceKm(anyDouble(), anyDouble(), anyDouble(), anyDouble()))
            .thenReturn(0.34);
        when(tripService.matchTrip(100L, 10L, 0.34))
            .thenReturn(matchedTrip);

        MatchResultDto result = matchingService.processRideRequest(request);

        assertThat(result.isMatched()).isTrue();
        assertThat(result.getDriverId()).isEqualTo(10L);
        assertThat(result.getTripId()).isEqualTo(100L);
        assertThat(result.getDistanceToPickupKm()).isEqualTo(0.34);

        // Verify WebSocket push was called
        verify(messagingTemplate).convertAndSend(eq("/topic/ride/match/1"), any(MatchResultDto.class));
    }

    @Test
    @DisplayName("Returns unmatched result when no driver is available")
    void returnsUnmatchedWhenNoDriverAvailable() {
        RideRequestDto request = RideRequestDto.builder()
            .riderId(2L).pickupLat(PICKUP_LAT).pickupLng(PICKUP_LNG).build();

        Rider rider = Rider.builder().id(2L).name("Bob Smith").phone("+1-555-0102").build();
        Trip pendingTrip = Trip.builder().id(200L).rider(rider).status(TripStatus.REQUESTED)
            .requestedAt(LocalDateTime.now()).build();

        when(tripService.createPendingTrip(eq(2L), any(), any(), any(), any()))
            .thenReturn(pendingTrip);
        when(matchingEngine.matchDriver(PICKUP_LAT, PICKUP_LNG))
            .thenReturn(Optional.empty());

        MatchResultDto result = matchingService.processRideRequest(request);

        assertThat(result.isMatched()).isFalse();
        assertThat(result.getTripId()).isEqualTo(200L);
        assertThat(result.getMessage()).contains("No available driver");

        // WebSocket push still happens (with not-matched result)
        verify(messagingTemplate).convertAndSend(eq("/topic/ride/match/2"), any(MatchResultDto.class));
        // Trip match should NOT be called
        verify(tripService, never()).matchTrip(anyLong(), anyLong(), anyDouble());
    }
}
