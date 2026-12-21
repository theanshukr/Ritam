package com.ritam.compliance.repository;

import com.ritam.compliance.entity.ComplianceAssessment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ComplianceAssessmentRepository extends JpaRepository<ComplianceAssessment, UUID> {
    List<ComplianceAssessment> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
}
