package com.ritam.field.repository;

import com.ritam.field.entity.EvidenceValidationResult;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface EvidenceValidationResultRepository extends JpaRepository<EvidenceValidationResult, UUID> {
    Optional<EvidenceValidationResult> findFirstByEvidenceRecordIdOrderByCreatedAtDesc(UUID evidenceRecordId);
}
