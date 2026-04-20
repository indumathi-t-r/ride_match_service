package com.example.ridematch.controller;

import com.example.ridematch.dto.MatchResultDto;
import com.example.ridematch.dto.RideRequestDto;
import com.example.ridematch.dto.TripResponseDto;
import com.example.ridematch.entity.Rider;
import com.example.ridematch.service.MatchingService;
import com.example.ridematch.service.RiderService;
import com.example.ridematch.service.TripService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST API for riders.
 * Useful for HTTP-based clients or testing without WebSocket.
 */
@RestController
@RequestMapping("/api/v1/rides")
@RequiredArgsConstructor
public class RideController {

    private final MatchingService matchingService;
    private final RiderService riderService;
    private final TripService tripService;

    // -------------------------------------------------------------------------
    // Ride matching
    // -------------------------------------------------------------------------

    /**
     * POST /api/v1/rides/request
     * Triggers the matching flow and returns the result synchronously.
     * (WebSocket subscribers also receive the push notification.)
     */
    @PostMapping("/request")
    public ResponseEntity<MatchResultDto> requestRide(@Valid @RequestBody RideRequestDto request) {
        MatchResultDto result = matchingService.processRideRequest(request);
        HttpStatus status = result.isMatched() ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE;
        return ResponseEntity.status(status).body(result);
    }

    // -------------------------------------------------------------------------
    // Trip queries
    // -------------------------------------------------------------------------

    @GetMapping("/trips/{tripId}")
    public ResponseEntity<TripResponseDto> getTrip(@PathVariable Long tripId) {
        return ResponseEntity.ok(tripService.getTripById(tripId));
    }

    @PostMapping("/trips/{tripId}/complete")
    public ResponseEntity<TripResponseDto> completeTrip(@PathVariable Long tripId) {
        return ResponseEntity.ok(tripService.toDto(tripService.completeTrip(tripId)));
    }

    @PostMapping("/trips/{tripId}/cancel")
    public ResponseEntity<TripResponseDto> cancelTrip(@PathVariable Long tripId) {
        return ResponseEntity.ok(tripService.toDto(tripService.cancelTrip(tripId)));
    }

    @GetMapping("/riders/{riderId}/trips")
    public ResponseEntity<List<TripResponseDto>> getRiderTrips(@PathVariable Long riderId) {
        return ResponseEntity.ok(tripService.getTripsByRider(riderId));
    }

    // -------------------------------------------------------------------------
    // Rider admin
    // -------------------------------------------------------------------------

    @PostMapping("/riders")
    public ResponseEntity<Rider> createRider(@RequestBody Rider rider) {
        return ResponseEntity.status(HttpStatus.CREATED).body(riderService.createRider(rider));
    }

    @GetMapping("/riders")
    public ResponseEntity<List<Rider>> listRiders() {
        return ResponseEntity.ok(riderService.getAllRiders());
    }
}
