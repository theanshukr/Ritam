package com.ritam.risk.repository;

import com.ritam.risk.entity.EnvironmentalRiskAiInterpretation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface EnvironmentalRiskAiInterpretationRepository extends JpaRepository<EnvironmentalRiskAiInterpretation, UUID> {
    Optional<EnvironmentalRiskAiInterpretation> findFirstByRiskAssessmentIdOrderByCreatedAtDesc(UUID riskAssessmentId);
}
