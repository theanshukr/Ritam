package com.ritam.baseline.repository;

import com.ritam.baseline.entity.SpatialBaseline;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SpatialBaselineRepository extends JpaRepository<SpatialBaseline, UUID> {
    List<SpatialBaseline> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
}
