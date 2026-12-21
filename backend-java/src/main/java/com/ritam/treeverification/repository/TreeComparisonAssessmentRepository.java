package com.ritam.treeverification.repository;

import com.ritam.treeverification.entity.TreeComparisonAssessment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TreeComparisonAssessmentRepository extends JpaRepository<TreeComparisonAssessment, UUID> {
    List<TreeComparisonAssessment> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
}
