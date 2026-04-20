package com.example.ridematch.repository;

import com.example.ridematch.entity.Trip;
import com.example.ridematch.entity.enums.TripStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TripRepository extends JpaRepository<Trip, Long> {

    List<Trip> findByRiderIdOrderByRequestedAtDesc(Long riderId);

    List<Trip> findByDriverIdOrderByRequestedAtDesc(Long driverId);

    List<Trip> findByStatus(TripStatus status);

    @Query("SELECT t FROM Trip t WHERE t.rider.id = :riderId AND t.status IN ('REQUESTED','MATCHED','IN_PROGRESS')")
    Optional<Trip> findActiveByRiderId(@Param("riderId") Long riderId);

    @Query("SELECT t FROM Trip t JOIN FETCH t.rider JOIN FETCH t.driver WHERE t.id = :id")
    Optional<Trip> findByIdWithDetails(@Param("id") Long id);
}
