package com.ritam.compliance.repository;

import com.ritam.compliance.entity.ComplianceObligationResult;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ComplianceObligationResultRepository extends JpaRepository<ComplianceObligationResult, UUID> {
    List<ComplianceObligationResult> findByComplianceAssessmentId(UUID complianceAssessmentId);
}
