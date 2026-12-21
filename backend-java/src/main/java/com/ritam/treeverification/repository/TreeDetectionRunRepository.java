package com.ritam.treeverification.repository;

import com.ritam.treeverification.entity.TreeDetectionRun;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TreeDetectionRunRepository extends JpaRepository<TreeDetectionRun, UUID> {
    List<TreeDetectionRun> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
    List<TreeDetectionRun> findByDatasetIdOrderByCreatedAtDesc(UUID datasetId);
}
