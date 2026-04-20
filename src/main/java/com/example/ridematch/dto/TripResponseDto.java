package com.example.ridematch.dto;

import com.example.ridematch.entity.enums.TripStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TripResponseDto {

    private Long tripId;
    private Long riderId;
    private String riderName;
    private Long driverId;
    private String driverName;
    private String vehicleNumber;
    private Double pickupLat;
    private Double pickupLng;
    private Double dropoffLat;
    private Double dropoffLng;
    private TripStatus status;
    private LocalDateTime requestedAt;
    private LocalDateTime matchedAt;
    private LocalDateTime completedAt;
    private Double distanceKm;
}
