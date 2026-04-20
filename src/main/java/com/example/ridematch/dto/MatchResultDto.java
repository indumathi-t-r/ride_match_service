package com.example.ridematch.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MatchResultDto {

    private boolean matched;

    // Trip info
    private Long tripId;
    private Long riderId;

    // Matched driver info
    private Long driverId;
    private String driverName;
    private String vehicleNumber;
    private Double driverLat;
    private Double driverLng;

    // Distance from driver to pickup
    private Double distanceToPickupKm;

    // Reason when not matched
    private String message;
}
