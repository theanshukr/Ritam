package com.ritam.satellite.repository;

import com.ritam.satellite.entity.SatelliteScene;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SatelliteSceneRepository extends JpaRepository<SatelliteScene, UUID> {
    List<SatelliteScene> findByProjectIdOrderByAcquisitionDateDesc(UUID projectId);
}
