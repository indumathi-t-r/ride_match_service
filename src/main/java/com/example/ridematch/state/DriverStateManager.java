package com.example.ridematch.state;

import com.example.ridematch.entity.Driver;
import com.example.ridematch.entity.enums.DriverStatus;
import com.example.ridematch.repository.DriverRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe in-memory registry of all known drivers.
 *
 * Design notes:
 *  - ConcurrentHashMap gives O(1) lookup and lock-free reads.
 *  - DriverLocationState holds an AtomicBoolean per driver for CAS-based claim.
 *  - DB is the source of truth for persistence; this cache is the source of
 *    truth for sub-millisecond availability checks during matching.
 *  - A @Scheduled refresh re-syncs the cache every 60 s in case the app
 *    restarts and drivers were already persisted.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DriverStateManager {

    private final DriverRepository driverRepository;

    // Key: driverId → in-memory state
    private final ConcurrentHashMap<Long, DriverLocationState> driverCache = new ConcurrentHashMap<>();

    // -------------------------------------------------------------------------
    // Lifecycle
    // -------------------------------------------------------------------------

    @PostConstruct
    public void loadFromDatabase() {
        List<Driver> all = driverRepository.findAll();
        all.forEach(d -> driverCache.put(d.getId(), toState(d)));
        log.info("DriverStateManager initialised with {} drivers", all.size());
    }

    @Scheduled(fixedDelay = 60_000)
    public void refreshCache() {
        List<Driver> all = driverRepository.findAll();
        all.forEach(d -> driverCache.merge(d.getId(), toState(d), (existing, fresh) -> {
            // Preserve in-memory availability flag — DB may lag behind
            if (!existing.isAvailable()) {
                fresh.setOffline();   // keep claimed/offline status
            }
            return existing;          // keep existing state to preserve AtomicBoolean CAS
        }));
        log.debug("Driver cache refreshed: {} drivers", driverCache.size());
    }

    // -------------------------------------------------------------------------
    // Write operations
    // -------------------------------------------------------------------------

    /**
     * Register or update a driver's location and availability.
     * Called on every DriverLocationDto message received via WebSocket.
     */
    public void updateDriver(Long driverId, double lat, double lng, boolean available) {
        driverCache.compute(driverId, (id, existing) -> {
            if (existing == null) {
                // Driver not yet in cache — load from DB or create stub
                return driverRepository.findById(id)
                    .map(d -> {
                        DriverLocationState s = toState(d);
                        s.updateLocation(lat, lng);
                        if (!available) s.setOffline();
                        return s;
                    })
                    .orElse(null);
            }
            existing.updateLocation(lat, lng);
            if (available) {
                existing.release();
            } else {
                existing.setOffline();
            }
            return existing;
        });
    }

    /**
     * Atomically claim a driver for a trip (CAS on AtomicBoolean).
     * @return true if this caller successfully claimed the driver.
     */
    public boolean tryClaimDriver(Long driverId) {
        DriverLocationState state = driverCache.get(driverId);
        return state != null && state.tryClaimForTrip();
    }

    /**
     * Release a previously claimed driver back to AVAILABLE.
     * Called when a trip is completed or cancelled.
     */
    public void releaseDriver(Long driverId) {
        DriverLocationState state = driverCache.get(driverId);
        if (state != null) {
            state.release();
        }
    }

    public void setOffline(Long driverId) {
        DriverLocationState state = driverCache.get(driverId);
        if (state != null) {
            state.setOffline();
        }
    }

    // -------------------------------------------------------------------------
    // Read operations
    // -------------------------------------------------------------------------

    public Optional<DriverLocationState> getDriver(Long driverId) {
        return Optional.ofNullable(driverCache.get(driverId));
    }

    /** Returns a snapshot view of all drivers (available and unavailable). */
    public Collection<DriverLocationState> getAllDrivers() {
        return driverCache.values();
    }

    public int availableCount() {
        return (int) driverCache.values().stream().filter(DriverLocationState::isAvailable).count();
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private DriverLocationState toState(Driver d) {
        boolean avail = d.getStatus() == DriverStatus.AVAILABLE;
        return new DriverLocationState(
            d.getId(), d.getName(), d.getVehicleNumber(),
            d.getLatitude(), d.getLongitude(), avail
        );
    }
}
