package com.ritam.change.repository;

import com.ritam.change.entity.EnvironmentalChangeZone;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EnvironmentalChangeZoneRepository extends JpaRepository<EnvironmentalChangeZone, UUID> {
    List<EnvironmentalChangeZone> findByAssessmentIdOrderByEstimatedAreaHaDesc(UUID assessmentId);
    List<EnvironmentalChangeZone> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
}
