package com.example.ridematch.engine;

import com.example.ridematch.state.DriverLocationState;
import com.example.ridematch.state.DriverStateManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MatchingEngineTest {

    @Mock
    private DriverStateManager driverStateManager;

    @InjectMocks
    private MatchingEngine matchingEngine;

    // San Francisco downtown
    private static final double RIDER_LAT = 37.7749;
    private static final double RIDER_LNG = -122.4194;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(matchingEngine, "radiusKm", 5.0);
        ReflectionTestUtils.setField(matchingEngine, "maxCandidates", 10);
    }

    // -------------------------------------------------------------------------
    // Distance calculation
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("Haversine distance between same point is zero")
    void distanceSamePoint() {
        double dist = matchingEngine.computeDistanceKm(RIDER_LAT, RIDER_LNG, RIDER_LAT, RIDER_LNG);
        assertThat(dist).isLessThan(0.001);
    }

    @Test
    @DisplayName("Haversine distance between SF and LA is approximately 559 km")
    void distanceSfToLa() {
        // Los Angeles: 34.0522, -118.2437
        double dist = matchingEngine.computeDistanceKm(RIDER_LAT, RIDER_LNG, 34.0522, -118.2437);
        assertThat(dist).isBetween(555.0, 565.0);
    }

    @Test
    @DisplayName("Driver within radius is returned as nearest match")
    void matchesNearestDriver() {
        // Driver 0.5 km away from rider — well within 5 km radius
        DriverLocationState nearbyDriver = new DriverLocationState(
            1L, "Tom Harris", "CA-D001",
            37.7798, -122.4194,  // ~0.54 km north of rider
            true
        );

        when(driverStateManager.getAllDrivers()).thenReturn(List.of(nearbyDriver));
        when(driverStateManager.tryClaimDriver(1L)).thenReturn(true);

        Optional<DriverLocationState> result = matchingEngine.matchDriver(RIDER_LAT, RIDER_LNG);

        assertThat(result).isPresent();
        assertThat(result.get().getDriverId()).isEqualTo(1L);
    }

    @Test
    @DisplayName("Driver beyond radius is not matched")
    void noMatchWhenDriverTooFar() {
        // Driver 10 km away — beyond 5 km radius
        DriverLocationState farDriver = new DriverLocationState(
            2L, "Sara Lee", "CA-D002",
            37.8649, -122.4194,  // ~10 km north
            true
        );

        when(driverStateManager.getAllDrivers()).thenReturn(List.of(farDriver));

        Optional<DriverLocationState> result = matchingEngine.matchDriver(RIDER_LAT, RIDER_LNG);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("Returns nearest driver when multiple drivers are in range")
    void returnsNearestWhenMultipleAvailable() {
        DriverLocationState closer = new DriverLocationState(
            1L, "Tom Harris", "CA-D001", 37.7780, -122.4194, true  // ~0.34 km
        );
        DriverLocationState farther = new DriverLocationState(
            2L, "Sara Lee", "CA-D002", 37.7820, -122.4194, true    // ~0.79 km
        );

        when(driverStateManager.getAllDrivers()).thenReturn(List.of(farther, closer));
        when(driverStateManager.tryClaimDriver(1L)).thenReturn(true);

        Optional<DriverLocationState> result = matchingEngine.matchDriver(RIDER_LAT, RIDER_LNG);

        assertThat(result).isPresent();
        assertThat(result.get().getDriverId()).isEqualTo(1L); // closer driver wins
    }

    @Test
    @DisplayName("Falls back to second driver when nearest is claimed concurrently")
    void fallsBackToNextWhenFirstIsClaimed() {
        DriverLocationState first = new DriverLocationState(
            1L, "Tom Harris", "CA-D001", 37.7780, -122.4194, true
        );
        DriverLocationState second = new DriverLocationState(
            2L, "Sara Lee", "CA-D002", 37.7800, -122.4194, true
        );

        when(driverStateManager.getAllDrivers()).thenReturn(List.of(first, second));
        // First CAS fails (another thread claimed driver 1), second succeeds
        when(driverStateManager.tryClaimDriver(1L)).thenReturn(false);
        when(driverStateManager.tryClaimDriver(2L)).thenReturn(true);

        Optional<DriverLocationState> result = matchingEngine.matchDriver(RIDER_LAT, RIDER_LNG);

        assertThat(result).isPresent();
        assertThat(result.get().getDriverId()).isEqualTo(2L);
    }

    @Test
    @DisplayName("Offline drivers are excluded from matching")
    void offlineDriverNotMatched() {
        DriverLocationState offline = new DriverLocationState(
            1L, "Tom Harris", "CA-D001", 37.7780, -122.4194, false // NOT available
        );

        when(driverStateManager.getAllDrivers()).thenReturn(List.of(offline));

        Optional<DriverLocationState> result = matchingEngine.matchDriver(RIDER_LAT, RIDER_LNG);

        assertThat(result).isEmpty();
    }

    // -------------------------------------------------------------------------
    // Concurrency test
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("Exactly one thread claims the driver under concurrent load")
    void concurrentMatchOnlyOneWinner() throws InterruptedException {
        DriverLocationState sharedDriver = new DriverLocationState(
            99L, "Shared Driver", "CA-X999", 37.7780, -122.4194, true
        );

        // Real DriverStateManager is NOT mocked here — we call tryClaimForTrip directly
        // to test the AtomicBoolean CAS behaviour.
        int threads = 50;
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go    = new CountDownLatch(1);
        AtomicInteger claims = new AtomicInteger(0);

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        for (int i = 0; i < threads; i++) {
            pool.submit(() -> {
                ready.countDown();
                try { go.await(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                if (sharedDriver.tryClaimForTrip()) {
                    claims.incrementAndGet();
                }
            });
        }

        ready.await();
        go.countDown();
        pool.shutdown();
        //noinspection ResultOfMethodCallIgnored
        pool.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS);

        assertThat(claims.get()).isEqualTo(1); // exactly one winner
    }
}
