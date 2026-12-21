package com.ritam.field.repository;

import com.ritam.field.entity.VisionDetection;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface VisionDetectionRepository extends JpaRepository<VisionDetection, UUID> {
    List<VisionDetection> findByVisionJobId(UUID visionJobId);
}
