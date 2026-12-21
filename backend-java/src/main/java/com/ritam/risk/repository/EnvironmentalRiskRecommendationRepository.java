package com.ritam.risk.repository;

import com.ritam.risk.entity.EnvironmentalRiskRecommendation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EnvironmentalRiskRecommendationRepository extends JpaRepository<EnvironmentalRiskRecommendation, UUID> {
    List<EnvironmentalRiskRecommendation> findByRiskAssessmentId(UUID riskAssessmentId);
    void deleteByRiskAssessmentId(UUID riskAssessmentId);
}
