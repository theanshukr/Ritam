package com.ritam.compliance.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public final class ComplianceDecisionDtos {

    public record GenerateComplianceDecisionRequest(String ruleVersionLabel) {}

    public record AuthorityDecisionRequest(
            String decisionStatus,
            String comments,
            Boolean createFieldInspectionForGaps
    ) {}

    public record CreateCorrectiveActionRequest(
            UUID obligationId,
            String title,
            String description,
            UUID assignedTo,
            OffsetDateTime dueDate
    ) {}

    public record UpdateCorrectiveActionRequest(String status) {}

    public record ComplianceAssessmentDto(
            UUID id,
            UUID projectId,
            UUID ruleVersionId,
            String overallStatus,
            String decisionStatus,
            Integer totalObligations,
            Integer compliantCount,
            Integer partiallyCompliantCount,
            Integer nonCompliantCount,
            Integer pendingVerificationCount,
            Integer insufficientEvidenceCount,
            Integer overdueCount,
            Integer notAssessableCount,
            OffsetDateTime reviewedAt,
            String authorityComments,
            OffsetDateTime createdAt
    ) {}

    public record ComplianceObligationDetailDto(
            UUID id,
            UUID obligationId,
            String obligationDescription,
            String category,
            String ruleType,
            Double requiredTarget,
            String targetUnit,
            Double verifiedAchievement,
            Double calculatedPct,
            String calculationMethod,
            String complianceStatus,
            String evidenceSufficiency,
            String riskCategory,
            OffsetDateTime deadline,
            String explanation
    ) {}
}
