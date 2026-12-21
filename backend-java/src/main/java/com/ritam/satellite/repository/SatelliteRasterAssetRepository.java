package com.ritam.satellite.repository;

import com.ritam.satellite.entity.SatelliteRasterAsset;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SatelliteRasterAssetRepository extends JpaRepository<SatelliteRasterAsset, UUID> {
    List<SatelliteRasterAsset> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
}
