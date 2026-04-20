package com.example.ridematch.service;

import com.example.ridematch.dto.DriverLocationDto;
import com.example.ridematch.entity.Driver;
import com.example.ridematch.entity.enums.DriverStatus;
import com.example.ridematch.exception.DriverNotFoundException;
import com.example.ridematch.repository.DriverRepository;
import com.example.ridematch.state.DriverStateManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class DriverService {

    private final DriverRepository driverRepository;
    private final DriverStateManager driverStateManager;

    // -------------------------------------------------------------------------
    // Location update — hot path (called every few seconds per driver)
    // -------------------------------------------------------------------------

    /**
     * Process an incoming driver location ping.
     * 1. Update in-memory cache immediately (sub-ms, no DB).
     * 2. Persist to DB asynchronously via JPA (batch-friendly).
     */
    @Transactional
    public void handleLocationUpdate(DriverLocationDto dto) {
        Long driverId = dto.getDriverId();

        // Validate driver exists (once — after that the cache handles it)
        Driver driver = driverRepository.findById(driverId)
            .orElseThrow(() -> new DriverNotFoundException(driverId));

        // Update in-memory cache (lock-free, atomic)
        driverStateManager.updateDriver(driverId, dto.getLatitude(), dto.getLongitude(), dto.isAvailable());

        // Persist to DB
        driverRepository.updateLocation(driverId, dto.getLatitude(), dto.getLongitude());

        DriverStatus newStatus = dto.isAvailable() ? DriverStatus.AVAILABLE : DriverStatus.OFFLINE;
        if (driver.getStatus() != newStatus) {
            driver.setStatus(newStatus);
            driver.setLastUpdated(LocalDateTime.now());
            driverRepository.save(driver);
        }

        log.debug("Driver {} location updated ({}, {}), available={}",
            driverId, dto.getLatitude(), dto.getLongitude(), dto.isAvailable());
    }

    // -------------------------------------------------------------------------
    // CRUD / admin
    // -------------------------------------------------------------------------

    public List<Driver> getAllDrivers() {
        return driverRepository.findAll();
    }

    public Driver getDriver(Long id) {
        return driverRepository.findById(id)
            .orElseThrow(() -> new DriverNotFoundException(id));
    }

    public List<Driver> getAvailableDrivers() {
        return driverRepository.findByStatus(DriverStatus.AVAILABLE);
    }

    @Transactional
    public Driver createDriver(Driver driver) {
        driver.setStatus(DriverStatus.AVAILABLE);
        driver.setLastUpdated(LocalDateTime.now());
        Driver saved = driverRepository.save(driver);
        driverStateManager.updateDriver(saved.getId(),
            saved.getLatitude(), saved.getLongitude(), true);
        return saved;
    }

    @Transactional
    public void markOnTrip(Long driverId) {
        driverRepository.updateStatusConditionally(driverId,
            DriverStatus.AVAILABLE, DriverStatus.ON_TRIP);
    }

    @Transactional
    public void markAvailable(Long driverId) {
        Driver driver = driverRepository.findById(driverId)
            .orElseThrow(() -> new DriverNotFoundException(driverId));
        driver.setStatus(DriverStatus.AVAILABLE);
        driver.setLastUpdated(LocalDateTime.now());
        driverRepository.save(driver);
        driverStateManager.releaseDriver(driverId);
    }
}
