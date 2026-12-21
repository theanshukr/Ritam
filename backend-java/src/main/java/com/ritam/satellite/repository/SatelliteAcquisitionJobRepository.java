package com.ritam.satellite.repository;

import com.ritam.satellite.entity.SatelliteAcquisitionJob;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SatelliteAcquisitionJobRepository extends JpaRepository<SatelliteAcquisitionJob, UUID> {
    List<SatelliteAcquisitionJob> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
    Optional<SatelliteAcquisitionJob> findTopByObservationIdOrderByCreatedAtDesc(UUID observationId);
}
