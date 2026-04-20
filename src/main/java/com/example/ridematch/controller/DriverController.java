package com.example.ridematch.controller;

import com.example.ridematch.dto.DriverLocationDto;
import com.example.ridematch.entity.Driver;
import com.example.ridematch.entity.enums.DriverStatus;
import com.example.ridematch.service.DriverService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * REST API for driver management and location updates.
 * Drivers may also send location via WebSocket (/app/driver/location).
 */
@RestController
@RequestMapping("/api/v1/drivers")
@RequiredArgsConstructor
public class DriverController {

    private final DriverService driverService;

    @PostMapping
    public ResponseEntity<Driver> createDriver(@RequestBody Driver driver) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(driverService.createDriver(driver));
    }

    @GetMapping
    public ResponseEntity<List<Driver>> listDrivers(
            @RequestParam(required = false) DriverStatus status) {
        List<Driver> drivers = status != null
            ? driverService.getAvailableDrivers()
            : driverService.getAllDrivers();
        return ResponseEntity.ok(drivers);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Driver> getDriver(@PathVariable Long id) {
        return ResponseEntity.ok(driverService.getDriver(id));
    }

    /**
     * HTTP alternative to WebSocket location update.
     * PUT /api/v1/drivers/{id}/location
     */
    @PutMapping("/{id}/location")
    public ResponseEntity<Map<String, String>> updateLocation(
            @PathVariable Long id,
            @Valid @RequestBody DriverLocationDto dto) {
        dto.setDriverId(id);
        driverService.handleLocationUpdate(dto);
        return ResponseEntity.ok(Map.of("status", "updated"));
    }

    @PutMapping("/{id}/available")
    public ResponseEntity<Map<String, String>> setAvailable(@PathVariable Long id) {
        driverService.markAvailable(id);
        return ResponseEntity.ok(Map.of("status", "available"));
    }
}
