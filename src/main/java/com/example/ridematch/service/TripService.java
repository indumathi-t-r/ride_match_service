package com.example.ridematch.service;

import com.example.ridematch.dto.TripResponseDto;
import com.example.ridematch.entity.Driver;
import com.example.ridematch.entity.Rider;
import com.example.ridematch.entity.Trip;
import com.example.ridematch.entity.enums.TripStatus;
import com.example.ridematch.exception.DriverNotFoundException;
import com.example.ridematch.exception.RiderNotFoundException;
import com.example.ridematch.repository.DriverRepository;
import com.example.ridematch.repository.RiderRepository;
import com.example.ridematch.repository.TripRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class TripService {

    private final TripRepository tripRepository;
    private final RiderRepository riderRepository;
    private final DriverRepository driverRepository;
    private final DriverService driverService;

    @Transactional
    public Trip createPendingTrip(Long riderId, Double pickupLat, Double pickupLng,
                                   Double dropoffLat, Double dropoffLng) {
        Rider rider = riderRepository.findById(riderId)
            .orElseThrow(() -> new RiderNotFoundException(riderId));

        Trip trip = Trip.builder()
            .rider(rider)
            .pickupLat(pickupLat)
            .pickupLng(pickupLng)
            .dropoffLat(dropoffLat)
            .dropoffLng(dropoffLng)
            .status(TripStatus.REQUESTED)
            .requestedAt(LocalDateTime.now())
            .build();

        return tripRepository.save(trip);
    }

    @Transactional
    public Trip matchTrip(Long tripId, Long driverId, double distanceKm) {
        Trip trip = tripRepository.findById(tripId)
            .orElseThrow(() -> new IllegalArgumentException("Trip not found: " + tripId));

        Driver driver = driverRepository.findById(driverId)
            .orElseThrow(() -> new DriverNotFoundException(driverId));

        trip.setDriver(driver);
        trip.setStatus(TripStatus.MATCHED);
        trip.setMatchedAt(LocalDateTime.now());
        trip.setDistanceKm(distanceKm);

        // Persist driver status change in the same transaction
        driverService.markOnTrip(driverId);

        return tripRepository.save(trip);
    }

    @Transactional
    public Trip completeTrip(Long tripId) {
        Trip trip = tripRepository.findById(tripId)
            .orElseThrow(() -> new IllegalArgumentException("Trip not found: " + tripId));

        trip.setStatus(TripStatus.COMPLETED);
        trip.setCompletedAt(LocalDateTime.now());

        if (trip.getDriver() != null) {
            driverService.markAvailable(trip.getDriver().getId());
        }

        return tripRepository.save(trip);
    }

    @Transactional
    public Trip cancelTrip(Long tripId) {
        Trip trip = tripRepository.findById(tripId)
            .orElseThrow(() -> new IllegalArgumentException("Trip not found: " + tripId));

        trip.setStatus(TripStatus.CANCELLED);

        if (trip.getDriver() != null) {
            driverService.markAvailable(trip.getDriver().getId());
        }

        return tripRepository.save(trip);
    }

    @Transactional(readOnly = true)
    public List<TripResponseDto> getTripsByRider(Long riderId) {
        return tripRepository.findByRiderIdOrderByRequestedAtDesc(riderId)
            .stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public TripResponseDto getTripById(Long tripId) {
        return tripRepository.findByIdWithDetails(tripId)
            .map(this::toDto)
            .orElseThrow(() -> new IllegalArgumentException("Trip not found: " + tripId));
    }

    // -------------------------------------------------------------------------
    // Mapper
    // -------------------------------------------------------------------------

    public TripResponseDto toDto(Trip trip) {
        return TripResponseDto.builder()
            .tripId(trip.getId())
            .riderId(trip.getRider().getId())
            .riderName(trip.getRider().getName())
            .driverId(trip.getDriver() != null ? trip.getDriver().getId() : null)
            .driverName(trip.getDriver() != null ? trip.getDriver().getName() : null)
            .vehicleNumber(trip.getDriver() != null ? trip.getDriver().getVehicleNumber() : null)
            .pickupLat(trip.getPickupLat())
            .pickupLng(trip.getPickupLng())
            .dropoffLat(trip.getDropoffLat())
            .dropoffLng(trip.getDropoffLng())
            .status(trip.getStatus())
            .requestedAt(trip.getRequestedAt())
            .matchedAt(trip.getMatchedAt())
            .completedAt(trip.getCompletedAt())
            .distanceKm(trip.getDistanceKm())
            .build();
    }
}
