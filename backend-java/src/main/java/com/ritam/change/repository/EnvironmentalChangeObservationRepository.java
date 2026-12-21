package com.ritam.change.repository;

import com.ritam.change.entity.EnvironmentalChangeObservation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EnvironmentalChangeObservationRepository extends JpaRepository<EnvironmentalChangeObservation, UUID> {
    List<EnvironmentalChangeObservation> findByAssessmentIdOrderByAcquisitionDateAsc(UUID assessmentId);
}
