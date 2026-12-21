package com.ritam.baseline.repository;

import com.ritam.baseline.entity.SpatialBaselineApproval;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SpatialBaselineApprovalRepository extends JpaRepository<SpatialBaselineApproval, UUID> {
    List<SpatialBaselineApproval> findBySpatialBaselineIdOrderByCreatedAtDesc(UUID spatialBaselineId);
}
