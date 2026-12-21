package com.ritam.compliance.repository;

import com.ritam.compliance.entity.ComplianceDecisionHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ComplianceDecisionHistoryRepository extends JpaRepository<ComplianceDecisionHistory, UUID> {
    List<ComplianceDecisionHistory> findByComplianceAssessmentIdOrderByCreatedAtDesc(UUID complianceAssessmentId);
}
