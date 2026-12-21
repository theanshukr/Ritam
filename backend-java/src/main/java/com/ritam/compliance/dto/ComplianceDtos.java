package com.ritam.compliance.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.ritam.obligation.entity.ObligationCategory;
import com.ritam.obligation.entity.ObligationStatus;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ComplianceDtos {

    public record ObligationComplianceDetail(
            @JsonProperty("obligation_id") UUID obligationId,
            ObligationCategory category,
            String description,
            ObligationStatus status,
            @JsonProperty("has_current_evidence") boolean hasCurrentEvidence,
            @JsonProperty("has_spatial_evidence") boolean hasSpatialEvidence,
            @JsonProperty("has_field_verified_evidence") boolean hasFieldVerifiedEvidence,
            @JsonProperty("covered_for_kpi") boolean coveredForKpi,
            @JsonProperty("verified_evidence_count") int verifiedEvidenceCount,
            OffsetDateTime deadline,
            boolean overdue,
            @JsonProperty("applied_criteria") Map<String, Object> appliedCriteria,
            String evaluationReason
    ) {}

    public record ProjectComplianceResponse(
            @JsonProperty("project_id") UUID projectId,
            @JsonProperty("compliance_status") String complianceStatus,
            @JsonProperty("total_obligations") int totalObligations,
            @JsonProperty("verified_obligations") int verifiedObligations,
            @JsonProperty("pending_obligations") int pendingObligations,
            @JsonProperty("overdue_obligations") int overdueObligations,
            @JsonProperty("covered_obligations") int coveredObligations,
            @JsonProperty("verified_obligation_coverage_pct") double verifiedObligationCoveragePct,
            @JsonProperty("target_trees") int targetTrees,
            @JsonProperty("verified_trees") int verifiedTrees,
            @JsonProperty("surviving_trees") int survivingTrees,
            @JsonProperty("verification_rate") double verificationRate,
            @JsonProperty("survival_rate") double survivalRate,
            @JsonProperty("status_breakdown") Map<String, Integer> statusBreakdown,
            @JsonProperty("evaluated_at") OffsetDateTime evaluatedAt
    ) {}
}
