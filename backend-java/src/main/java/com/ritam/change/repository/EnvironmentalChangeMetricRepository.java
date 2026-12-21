package com.ritam.change.repository;

import com.ritam.change.entity.EnvironmentalChangeMetric;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface EnvironmentalChangeMetricRepository extends JpaRepository<EnvironmentalChangeMetric, UUID> {
    Optional<EnvironmentalChangeMetric> findByAssessmentId(UUID assessmentId);
}
