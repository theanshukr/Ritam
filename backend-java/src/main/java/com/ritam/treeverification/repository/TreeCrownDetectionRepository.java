package com.ritam.treeverification.repository;

import com.ritam.treeverification.entity.TreeCrownDetection;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TreeCrownDetectionRepository extends JpaRepository<TreeCrownDetection, UUID> {
    List<TreeCrownDetection> findByDetectionRunIdOrderByDetectionConfidenceDesc(UUID detectionRunId);
}
