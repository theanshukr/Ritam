package com.ritam.change.controller;

import com.ritam.change.dto.EnvironmentalChangeDtos.*;
import com.ritam.change.entity.*;
import com.ritam.change.service.EnvironmentalChangeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class EnvironmentalChangeController {

    private final EnvironmentalChangeService changeService;

    @GetMapping("/api/v1/environmental-changes/overview")
    public ChangeOverviewDto getOverview() {
        return changeService.getOverview();
    }

    @PostMapping("/api/v1/projects/{projectId}/environmental-changes")
    @ResponseStatus(HttpStatus.CREATED)
    public AssessmentSummaryDto create(
            @PathVariable UUID projectId,
            @Valid @RequestBody CreateChangeAssessmentRequest request) {
        return changeService.createAssessment(projectId, request);
    }

    @GetMapping("/api/v1/projects/{projectId}/environmental-changes")
    public List<AssessmentSummaryDto> list(@PathVariable UUID projectId) {
        return changeService.listAssessments(projectId);
    }

    @PostMapping("/api/v1/projects/{projectId}/environmental-changes/{assessmentId}/process")
    public AssessmentSummaryDto startProcessing(
            @PathVariable UUID projectId,
            @PathVariable UUID assessmentId,
            @RequestBody(required = false) ProcessChangeAssessmentRequest request) {
        return changeService.startProcessing(projectId, assessmentId, request);
    }

    @GetMapping("/api/v1/projects/{projectId}/environmental-changes/{assessmentId}")
    public AssessmentSummaryDto get(@PathVariable UUID projectId, @PathVariable UUID assessmentId) {
        return changeService.getAssessment(projectId, assessmentId);
    }

    @GetMapping("/api/v1/projects/{projectId}/environmental-changes/{assessmentId}/status")
    public Map<String, Object> getStatus(@PathVariable UUID projectId, @PathVariable UUID assessmentId) {
        AssessmentSummaryDto dto = changeService.getAssessment(projectId, assessmentId);
        return Map.of(
                "assessmentId", dto.id(),
                "status", dto.status(),
                "evidenceQuality", dto.evidenceQuality(),
                "reviewStatus", dto.reviewStatus()
        );
    }

    @GetMapping("/api/v1/projects/{projectId}/environmental-changes/{assessmentId}/metrics")
    public ChangeMetricsDto getMetrics(@PathVariable UUID projectId, @PathVariable UUID assessmentId) {
        return changeService.getMetrics(projectId, assessmentId);
    }

    @GetMapping("/api/v1/projects/{projectId}/environmental-changes/{assessmentId}/zones")
    public List<ChangeZoneDto> getZones(@PathVariable UUID projectId, @PathVariable UUID assessmentId) {
        return changeService.getZones(projectId, assessmentId);
    }

    @GetMapping("/api/v1/projects/{projectId}/environmental-changes/{assessmentId}/comparisons")
    public List<EnvironmentalChangeComparison> getComparisons(
            @PathVariable UUID projectId, @PathVariable UUID assessmentId) {
        return changeService.getComparisons(projectId, assessmentId);
    }

    @GetMapping("/api/v1/projects/{projectId}/environmental-changes/{assessmentId}/indicators")
    public Map<String, Object> getIndicators(@PathVariable UUID projectId, @PathVariable UUID assessmentId) {
        ChangeMetricsDto m = changeService.getMetrics(projectId, assessmentId);
        return Map.of(
                "ndviDeltaMean", m.ndviDeltaMean() != null ? m.ndviDeltaMean() : 0.0,
                "declinePct", m.declinePct(),
                "gainPct", m.gainPct(),
                "stablePct", m.stablePct(),
                "waterMetrics", m.waterMetrics() != null ? m.waterMetrics() : Map.of(),
                "landCoverTransitions", m.landCoverTransitions() != null ? m.landCoverTransitions() : Map.of(),
                "sarIndicators", m.sarIndicators() != null ? m.sarIndicators() : Map.of()
        );
    }

    @GetMapping("/api/v1/projects/{projectId}/environmental-changes/{assessmentId}/observations")
    public List<EnvironmentalChangeObservation> getObservations(
            @PathVariable UUID projectId, @PathVariable UUID assessmentId) {
        return changeService.getObservations(projectId, assessmentId);
    }

    @GetMapping("/api/v1/projects/{projectId}/environmental-changes/{assessmentId}/raster-assets")
    public List<EnvironmentalChangeRasterAsset> getRasterAssets(
            @PathVariable UUID projectId, @PathVariable UUID assessmentId) {
        return changeService.getRasterAssets(projectId, assessmentId);
    }

    @GetMapping("/api/v1/projects/{projectId}/environmental-changes/{assessmentId}/ai-interpretation")
    public EnvironmentalChangeAiInterpretation getAiInterpretation(
            @PathVariable UUID projectId, @PathVariable UUID assessmentId) {
        return changeService.getAiInterpretation(projectId, assessmentId);
    }

    @PostMapping("/api/v1/projects/{projectId}/environmental-changes/{assessmentId}/submit")
    public AssessmentSummaryDto submit(
            @PathVariable UUID projectId,
            @PathVariable UUID assessmentId,
            @RequestBody(required = false) ReviewDecisionRequest request) {
        return changeService.submitForReview(projectId, assessmentId, request);
    }

    @PostMapping("/api/v1/projects/{projectId}/environmental-changes/{assessmentId}/approve")
    @PreAuthorize("hasAnyRole('ADMIN', 'AUTHORITY')")
    public AssessmentSummaryDto approve(
            @PathVariable UUID projectId,
            @PathVariable UUID assessmentId,
            @RequestBody(required = false) ReviewDecisionRequest request) {
        return changeService.approve(projectId, assessmentId, request);
    }

    @PostMapping("/api/v1/projects/{projectId}/environmental-changes/{assessmentId}/reject")
    @PreAuthorize("hasAnyRole('ADMIN', 'AUTHORITY')")
    public AssessmentSummaryDto reject(
            @PathVariable UUID projectId,
            @PathVariable UUID assessmentId,
            @RequestBody(required = false) ReviewDecisionRequest request) {
        return changeService.reject(projectId, assessmentId, request);
    }

    @GetMapping("/api/v1/projects/{projectId}/environmental-changes/{assessmentId}/history")
    public List<EnvironmentalChangeReviewHistory> getHistory(
            @PathVariable UUID projectId, @PathVariable UUID assessmentId) {
        return changeService.getReviewHistory(projectId, assessmentId);
    }
}
