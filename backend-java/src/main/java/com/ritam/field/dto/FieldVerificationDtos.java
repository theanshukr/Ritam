package com.ritam.field.dto;

import jakarta.validation.constraints.NotBlank;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class FieldVerificationDtos {

    public record CreateInspectionRequest(
            @NotBlank String title,
            String instructions,
            UUID obligationId,
            UUID changeAssessmentId,
            UUID riskAlertId,
            UUID assignedInspectorId,
            Double targetLat,
            Double targetLng,
            String priority,
            String severity,
            OffsetDateTime deadline
    ) {}

    public record AssignInspectorRequest(UUID inspectorId) {}

    public record InspectionStatusRequest(String status, String comments) {}

    public record LinkObligationRequest(UUID obligationId, UUID inspectionId, String rationale) {}

    public record EvidenceReviewRequest(String decision, String comments) {}

    public record InspectionDto(
            UUID id,
            UUID projectId,
            UUID obligationId,
            UUID changeAssessmentId,
            UUID riskAlertId,
            String title,
            String instructions,
            UUID assignedInspectorId,
            Double targetLat,
            Double targetLng,
            String priority,
            String severity,
            String status,
            OffsetDateTime deadline,
            OffsetDateTime submittedAt,
            OffsetDateTime verifiedAt,
            String reviewerComments,
            OffsetDateTime createdAt
    ) {}

    public record VisionAnalysisSummaryDto(
            UUID jobId,
            UUID evidenceRecordId,
            String detectorModelId,
            String detectorLicense,
            String segmenterModelId,
            String segmenterLicense,
            String status,
            Integer detectionCount,
            Double totalSegmentedAreaPct,
            String annotatedStorageUrl,
            String aiSummary,
            String scientificDisclaimer,
            List<Map<String, Object>> detections,
            List<Map<String, Object>> segmentations
    ) {}
}
