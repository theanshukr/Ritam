package com.ritam.field.repository;

import com.ritam.field.entity.VisionAnalysisJob;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface VisionAnalysisJobRepository extends JpaRepository<VisionAnalysisJob, UUID> {
    Optional<VisionAnalysisJob> findFirstByEvidenceRecordIdOrderByCreatedAtDesc(UUID evidenceRecordId);
}
