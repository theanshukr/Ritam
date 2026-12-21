package com.ritam.change.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class EnvironmentalChangeDtos {

    public record CreateChangeAssessmentRequest(
            @NotBlank String title,
            @NotNull UUID baselineId,
            String comparisonMode,
            @NotNull LocalDate periodStart,
            @NotNull LocalDate periodEnd,
            Double declineThreshold,
            Double gainThreshold,
            String methodologyNotes,
            List<UUID> observationIds
    ) {}

    public record ProcessChangeAssessmentRequest(
            UUID baselineRasterAssetId,
            UUID currentRasterAssetId,
            Double baselineNdviOverride,
            Double currentNdviOverride,
            Double validPixelCoverageOverridePct,
            Double cloudCoverOverridePct,
            List<TemporalWindowInput> temporalWindows
    ) {}

    public record TemporalWindowInput(
            String periodLabel,
            LocalDate windowStart,
            LocalDate windowEnd,
            Double ndviMean,
            Double cloudCoverPct,
            Double validPixelPct
    ) {}

    public record ReviewDecisionRequest(
            String comments
    ) {}

    public record AssessmentSummaryDto(
            UUID id,
            UUID projectId,
            UUID baselineId,
            UUID baselineVersionId,
            UUID approvedGeometryId,
            UUID approvedGeometryVersionId,
            String title,
            String comparisonMode,
            LocalDate periodStart,
            LocalDate periodEnd,
            Double declineThreshold,
            Double gainThreshold,
            String status,
            String evidenceQuality,
            String reviewStatus,
            String methodologyNotes,
            String errorMessage,
            OffsetDateTime startedAt,
            OffsetDateTime completedAt,
            OffsetDateTime createdAt
    ) {}

    public record ChangeMetricsDto(
            UUID id,
            UUID assessmentId,
            Double baselineNdviMean,
            Double baselineNdviMedian,
            Double baselineNdviMin,
            Double baselineNdviMax,
            Double baselineNdviStd,
            Double currentNdviMean,
            Double currentNdviMedian,
            Double currentNdviMin,
            Double currentNdviMax,
            Double currentNdviStd,
            Double ndviDeltaMean,
            Double ndviDeltaMedian,
            Integer validPixelCount,
            Integer totalPixelCount,
            Double validCoveragePct,
            Double declinePct,
            Double gainPct,
            Double stablePct,
            Double estimatedDeclineAreaHa,
            Double estimatedGainAreaHa,
            Double estimatedStableAreaHa,
            Map<String, Object> waterMetrics,
            Map<String, Object> landCoverTransitions,
            Map<String, Object> sarIndicators,
            String formula,
            String processingVersion
    ) {}

    public record ChangeZoneDto(
            UUID id,
            String zoneType,
            String scientificClassification,
            String severity,
            Double meanNdviDelta,
            Double estimatedAreaHa,
            Boolean isPersistent,
            Map<String, Object> geometryGeoJson
    ) {}

    public record ChangeOverviewDto(
            long totalMonitoredProjects,
            long completedAssessments,
            long vegetationDeclineDetectedCount,
            double totalEstimatedDeclineAreaHa,
            long pendingReviews
    ) {}
}
