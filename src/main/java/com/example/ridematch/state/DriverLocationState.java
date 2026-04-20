package com.example.ridematch.state;

import lombok.Getter;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * In-memory representation of a driver tracked by DriverStateManager.
 * All fields are updated atomically to avoid locking overhead in the hot path.
 */
@Getter
public class DriverLocationState {

    private final Long driverId;
    private final String driverName;
    private final String vehicleNumber;

    /** Lat/Lng packed together so reads are always consistent. */
    private final AtomicReference<double[]> coordinates;

    /**
     * CAS flag: true  = driver is available for matching.
     *           false = already claimed (ON_TRIP) or offline.
     * Use compareAndSet(true, false) to atomically claim a driver.
     */
    private final AtomicBoolean available;

    /** Monotonic timestamp (System.currentTimeMillis) of last update. */
    private final AtomicLong lastUpdatedMs;

    public DriverLocationState(Long driverId, String driverName, String vehicleNumber,
                                double latitude, double longitude, boolean available) {
        this.driverId       = driverId;
        this.driverName     = driverName;
        this.vehicleNumber  = vehicleNumber;
        this.coordinates    = new AtomicReference<>(new double[]{latitude, longitude});
        this.available      = new AtomicBoolean(available);
        this.lastUpdatedMs  = new AtomicLong(System.currentTimeMillis());
    }

    public double getLatitude() {
        return coordinates.get()[0];
    }

    public double getLongitude() {
        return coordinates.get()[1];
    }

    public void updateLocation(double latitude, double longitude) {
        coordinates.set(new double[]{latitude, longitude});
        lastUpdatedMs.set(System.currentTimeMillis());
    }

    /**
     * Atomically claim this driver for a trip.
     * @return true if successfully claimed (was available), false if already taken.
     */
    public boolean tryClaimForTrip() {
        return available.compareAndSet(true, false);
    }

    public void release() {
        available.set(true);
        lastUpdatedMs.set(System.currentTimeMillis());
    }

    public void setOffline() {
        available.set(false);
    }

    public boolean isAvailable() {
        return available.get();
    }
}
