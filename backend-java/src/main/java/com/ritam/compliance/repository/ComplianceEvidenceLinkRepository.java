package com.ritam.compliance.repository;

import com.ritam.compliance.entity.ComplianceEvidenceLink;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ComplianceEvidenceLinkRepository extends JpaRepository<ComplianceEvidenceLink, UUID> {
    List<ComplianceEvidenceLink> findByComplianceAssessmentId(UUID complianceAssessmentId);
}
