package com.example.ridematch.repository;

import com.example.ridematch.entity.Driver;
import com.example.ridematch.entity.enums.DriverStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface DriverRepository extends JpaRepository<Driver, Long> {

    List<Driver> findByStatus(DriverStatus status);

    /**
     * Atomic status update — used to mark a driver ON_TRIP only if they are currently AVAILABLE.
     * Returns number of rows affected (1 = success, 0 = already claimed).
     */
    @Modifying
    @Query("UPDATE Driver d SET d.status = :newStatus WHERE d.id = :driverId AND d.status = :expectedStatus")
    int updateStatusConditionally(
        @Param("driverId")       Long driverId,
        @Param("expectedStatus") DriverStatus expectedStatus,
        @Param("newStatus")      DriverStatus newStatus
    );

    @Modifying
    @Query("UPDATE Driver d SET d.latitude = :lat, d.longitude = :lng, d.lastUpdated = CURRENT_TIMESTAMP WHERE d.id = :driverId")
    int updateLocation(
        @Param("driverId") Long driverId,
        @Param("lat")      Double lat,
        @Param("lng")      Double lng
    );
}
