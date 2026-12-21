package com.ritam.field.repository;

import com.ritam.field.entity.EvidenceObligationLink;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EvidenceObligationLinkRepository extends JpaRepository<EvidenceObligationLink, UUID> {
    List<EvidenceObligationLink> findByObligationId(UUID obligationId);
    List<EvidenceObligationLink> findByEvidenceRecordId(UUID evidenceRecordId);
    Optional<EvidenceObligationLink> findByEvidenceRecordIdAndObligationId(UUID evidenceRecordId, UUID obligationId);
}
