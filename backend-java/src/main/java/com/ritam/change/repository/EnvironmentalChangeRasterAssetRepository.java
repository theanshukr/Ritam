package com.ritam.change.repository;

import com.ritam.change.entity.EnvironmentalChangeRasterAsset;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EnvironmentalChangeRasterAssetRepository extends JpaRepository<EnvironmentalChangeRasterAsset, UUID> {
    List<EnvironmentalChangeRasterAsset> findByAssessmentIdOrderByCreatedAtDesc(UUID assessmentId);
}
