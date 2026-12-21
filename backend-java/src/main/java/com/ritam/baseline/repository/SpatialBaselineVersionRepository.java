package com.ritam.baseline.repository;

import com.ritam.baseline.entity.SpatialBaselineVersion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SpatialBaselineVersionRepository extends JpaRepository<SpatialBaselineVersion, UUID> {
    List<SpatialBaselineVersion> findBySpatialBaselineIdOrderByVersionNumberDesc(UUID spatialBaselineId);
    Optional<SpatialBaselineVersion> findTopBySpatialBaselineIdOrderByVersionNumberDesc(UUID spatialBaselineId);
}
