package com.ritam.change.repository;

import com.ritam.change.entity.EnvironmentalChangeAiInterpretation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface EnvironmentalChangeAiInterpretationRepository extends JpaRepository<EnvironmentalChangeAiInterpretation, UUID> {
    Optional<EnvironmentalChangeAiInterpretation> findFirstByAssessmentIdOrderByCreatedAtDesc(UUID assessmentId);
}
