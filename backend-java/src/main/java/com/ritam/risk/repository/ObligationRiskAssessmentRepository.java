package com.ritam.risk.repository;

import com.ritam.risk.entity.ObligationRiskAssessment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ObligationRiskAssessmentRepository extends JpaRepository<ObligationRiskAssessment, UUID> {
    List<ObligationRiskAssessment> findByRiskAssessmentIdOrderByRiskScoreDesc(UUID riskAssessmentId);
    void deleteByRiskAssessmentId(UUID riskAssessmentId);
}
