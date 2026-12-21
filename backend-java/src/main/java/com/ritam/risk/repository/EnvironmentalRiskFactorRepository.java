package com.ritam.risk.repository;

import com.ritam.risk.entity.EnvironmentalRiskFactor;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EnvironmentalRiskFactorRepository extends JpaRepository<EnvironmentalRiskFactor, UUID> {
    List<EnvironmentalRiskFactor> findByRiskAssessmentIdOrderByContributionScoreDesc(UUID riskAssessmentId);
    void deleteByRiskAssessmentId(UUID riskAssessmentId);
}
