package com.ritam.change.repository;

import com.ritam.change.entity.EnvironmentalChangeAssessment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EnvironmentalChangeAssessmentRepository extends JpaRepository<EnvironmentalChangeAssessment, UUID> {
    List<EnvironmentalChangeAssessment> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
    List<EnvironmentalChangeAssessment> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);
}
