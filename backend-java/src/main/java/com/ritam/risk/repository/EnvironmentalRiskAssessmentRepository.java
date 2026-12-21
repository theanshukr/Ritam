package com.ritam.risk.repository;

import com.ritam.risk.entity.EnvironmentalRiskAssessment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EnvironmentalRiskAssessmentRepository extends JpaRepository<EnvironmentalRiskAssessment, UUID> {
    List<EnvironmentalRiskAssessment> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
}
