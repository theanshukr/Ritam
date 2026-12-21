package com.ritam.risk.repository;

import com.ritam.risk.entity.ObligationEvidenceLink;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ObligationEvidenceLinkRepository extends JpaRepository<ObligationEvidenceLink, UUID> {
    List<ObligationEvidenceLink> findByRiskAssessmentId(UUID riskAssessmentId);
    List<ObligationEvidenceLink> findByRiskAssessmentIdAndObligationId(UUID riskAssessmentId, UUID obligationId);
    void deleteByRiskAssessmentId(UUID riskAssessmentId);
}
