package com.ritam.change.repository;

import com.ritam.change.entity.EnvironmentalChangeEvidence;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EnvironmentalChangeEvidenceRepository extends JpaRepository<EnvironmentalChangeEvidence, UUID> {
    List<EnvironmentalChangeEvidence> findByAssessmentIdOrderByCreatedAtDesc(UUID assessmentId);
}
