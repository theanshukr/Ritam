package com.ritam.compliance.repository;

import com.ritam.compliance.entity.CorrectiveAction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CorrectiveActionRepository extends JpaRepository<CorrectiveAction, UUID> {
    List<CorrectiveAction> findByProjectIdOrderByCreatedAtDesc(UUID projectId);
    List<CorrectiveAction> findByComplianceAssessmentId(UUID complianceAssessmentId);
}
