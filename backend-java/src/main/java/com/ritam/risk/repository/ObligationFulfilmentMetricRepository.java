package com.ritam.risk.repository;

import com.ritam.risk.entity.ObligationFulfilmentMetric;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ObligationFulfilmentMetricRepository extends JpaRepository<ObligationFulfilmentMetric, UUID> {
    List<ObligationFulfilmentMetric> findByRiskAssessmentId(UUID riskAssessmentId);
    void deleteByRiskAssessmentId(UUID riskAssessmentId);
}
