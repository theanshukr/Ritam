package com.ritam.satellite.repository;

import com.ritam.satellite.entity.SatelliteMission;
import com.ritam.satellite.entity.SatelliteObservation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SatelliteObservationRepository extends JpaRepository<SatelliteObservation, UUID> {
    List<SatelliteObservation> findByProjectIdOrderByAcquisitionDateDesc(UUID projectId);
    Optional<SatelliteObservation> findByProjectIdAndSceneIdAndMission(UUID projectId, String sceneId, SatelliteMission mission);
}
