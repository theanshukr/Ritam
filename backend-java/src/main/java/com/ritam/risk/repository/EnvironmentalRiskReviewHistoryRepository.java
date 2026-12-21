package com.ritam.risk.repository;

import com.ritam.risk.entity.EnvironmentalRiskReviewHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EnvironmentalRiskReviewHistoryRepository extends JpaRepository<EnvironmentalRiskReviewHistory, UUID> {
    List<EnvironmentalRiskReviewHistory> findByRiskAssessmentIdOrderByCreatedAtDesc(UUID riskAssessmentId);
}
