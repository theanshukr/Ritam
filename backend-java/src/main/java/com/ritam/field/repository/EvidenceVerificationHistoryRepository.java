package com.ritam.field.repository;

import com.ritam.field.entity.EvidenceVerificationHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EvidenceVerificationHistoryRepository extends JpaRepository<EvidenceVerificationHistory, UUID> {
    List<EvidenceVerificationHistory> findByEvidenceRecordIdOrderByCreatedAtDesc(UUID evidenceRecordId);
}
