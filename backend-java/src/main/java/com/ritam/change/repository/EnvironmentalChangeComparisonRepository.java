package com.ritam.change.repository;

import com.ritam.change.entity.EnvironmentalChangeComparison;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EnvironmentalChangeComparisonRepository extends JpaRepository<EnvironmentalChangeComparison, UUID> {
    List<EnvironmentalChangeComparison> findByAssessmentIdOrderByWindowStartAsc(UUID assessmentId);
}
