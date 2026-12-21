package com.ritam.field.repository;

import com.ritam.field.entity.VisionSegmentationResult;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface VisionSegmentationResultRepository extends JpaRepository<VisionSegmentationResult, UUID> {
    List<VisionSegmentationResult> findByVisionJobId(UUID visionJobId);
    List<VisionSegmentationResult> findByVisionJobIdOrderByPromptIndexAsc(UUID visionJobId);
}
