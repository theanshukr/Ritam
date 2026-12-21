package com.ritam.risk.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class RiskDtos {

    public record CreateRiskAssessmentRequest(
            UUID changeAssessmentId,
            String scoringConfigVersion
    ) {}

    public record UpdateAlertStatusRequest(
            String status,
            String resolutionNotes,
            UUID assignedReviewer
    ) {}

    public record RiskReviewDecisionRequest(
            String comments
    ) {}

    public record RiskAssessmentSummaryDto(
            UUID id,
            UUID projectId,
            UUID scoringConfigId,
            UUID changeAssessmentId,
            Double overallRiskScore,
            String riskCategory,
            Integer obligationsAssessed,
            Integer criticalObligations,
            Integer highRiskObligations,
            Integer overdueObligations,
            Integer insufficientEvidenceObligations,
            Double assessmentCompletenessPct,
            List<String> unavailableDimensions,
            String status,
            String reviewStatus,
            OffsetDateTime reviewedAt,
            OffsetDateTime createdAt
    ) {}

    public record ObligationRiskDetailDto(
            UUID id,
            UUID obligationId,
            String obligationDescription,
            String category,
            String normalizedType,
            String fulfilmentStatus,
            Double targetQuantity,
            String targetUnit,
            Double verifiedQuantity,
            Double fulfilmentPct,
            Double survivalRatePct,
            OffsetDateTime deadline,
            Long remainingDays,
            Long overdueDays,
            Double riskScore,
            String riskCategory,
            String evidenceSufficiency,
            Map<String, Double> dimensionScores,
            List<String> unavailableDimensions,
            String explanation
    ) {}
}
