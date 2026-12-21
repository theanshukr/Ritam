package com.ritam.evidence.repository;

import com.ritam.evidence.entity.EvidenceRecord;
import com.ritam.evidence.entity.EvidenceVerificationStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EvidenceRecordRepository extends JpaRepository<EvidenceRecord, UUID> {
    List<EvidenceRecord> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
    List<EvidenceRecord> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);
    List<EvidenceRecord> findByObligationIdAndVerificationStatus(UUID obligationId, EvidenceVerificationStatus status);
    List<EvidenceRecord> findByProjectIdAndVerificationStatus(UUID projectId, EvidenceVerificationStatus status);
}
