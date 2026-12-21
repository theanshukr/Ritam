package com.ritam.risk.controller;

import com.ritam.risk.dto.RiskDtos.*;
import com.ritam.risk.entity.*;
import com.ritam.risk.service.RiskIntelligenceService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/projects/{projectId}/risk-intelligence")
@RequiredArgsConstructor
public class RiskIntelligenceController {

    private final RiskIntelligenceService riskService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RiskAssessmentSummaryDto createAndCalculate(
            @PathVariable UUID projectId,
            @RequestBody(required = false) CreateRiskAssessmentRequest request) {
        return riskService.createAndCalculate(projectId, request);
    }

    @GetMapping
    public List<RiskAssessmentSummaryDto> list(@PathVariable UUID projectId) {
        return riskService.listAssessments(projectId);
    }

    @PostMapping("/{assessmentId}/calculate")
    public RiskAssessmentSummaryDto recalculate(
            @PathVariable UUID projectId,
            @PathVariable UUID assessmentId) {
        return riskService.recalculate(projectId, assessmentId);
    }

    @GetMapping("/{assessmentId}")
    public RiskAssessmentSummaryDto get(
            @PathVariable UUID projectId,
            @PathVariable UUID assessmentId) {
        return riskService.getAssessment(projectId, assessmentId);
    }

    @GetMapping("/{assessmentId}/summary")
    public Map<String, Object> getSummary(
            @PathVariable UUID projectId,
            @PathVariable UUID assessmentId) {
        RiskAssessmentSummaryDto dto = riskService.getAssessment(projectId, assessmentId);
        return Map.of(
                "assessment", dto,
                "aiInterpretation", safeAi(projectId, assessmentId)
        );
    }

    @GetMapping("/{assessmentId}/obligations")
    public List<ObligationRiskDetailDto> getObligations(
            @PathVariable UUID projectId,
            @PathVariable UUID assessmentId) {
        return riskService.getObligationRisks(projectId, assessmentId);
    }

    @GetMapping("/{assessmentId}/factors")
    public List<EnvironmentalRiskFactor> getFactors(
            @PathVariable UUID projectId,
            @PathVariable UUID assessmentId) {
        return riskService.getRiskFactors(projectId, assessmentId);
    }

    @GetMapping("/{assessmentId}/recommendations")
    public List<EnvironmentalRiskRecommendation> getRecommendations(
            @PathVariable UUID projectId,
            @PathVariable UUID assessmentId) {
        return riskService.getRecommendations(projectId, assessmentId);
    }

    @GetMapping("/{assessmentId}/evidence")
    public List<ObligationEvidenceLink> getEvidence(
            @PathVariable UUID projectId,
            @PathVariable UUID assessmentId) {
        return riskService.getEvidenceLinks(projectId, assessmentId);
    }

    @GetMapping("/{assessmentId}/evidence-gaps")
    public List<String> getEvidenceGaps(
            @PathVariable UUID projectId,
            @PathVariable UUID assessmentId) {
        EnvironmentalRiskAiInterpretation ai = riskService.getAiInterpretation(projectId, assessmentId);
        return ai.getEvidenceGapsJson() != null ? ai.getEvidenceGapsJson() : List.of();
    }

    @GetMapping("/{assessmentId}/ai-interpretation")
    public EnvironmentalRiskAiInterpretation getAiInterpretation(
            @PathVariable UUID projectId,
            @PathVariable UUID assessmentId) {
        return riskService.getAiInterpretation(projectId, assessmentId);
    }

    @GetMapping("/alerts")
    public List<EnvironmentalRiskAlert> getAlerts(@PathVariable UUID projectId) {
        return riskService.getAlerts(projectId);
    }

    @PatchMapping("/alerts/{alertId}")
    public EnvironmentalRiskAlert updateAlert(
            @PathVariable UUID projectId,
            @PathVariable UUID alertId,
            @RequestBody UpdateAlertStatusRequest request) {
        return riskService.updateAlert(projectId, alertId, request);
    }

    @PostMapping("/{assessmentId}/submit")
    public RiskAssessmentSummaryDto submit(
            @PathVariable UUID projectId,
            @PathVariable UUID assessmentId,
            @RequestBody(required = false) RiskReviewDecisionRequest request) {
        return riskService.submit(projectId, assessmentId, request);
    }

    @PostMapping("/{assessmentId}/approve")
    @PreAuthorize("hasAnyRole('ADMIN', 'AUTHORITY')")
    public RiskAssessmentSummaryDto approve(
            @PathVariable UUID projectId,
            @PathVariable UUID assessmentId,
            @RequestBody(required = false) RiskReviewDecisionRequest request) {
        return riskService.approve(projectId, assessmentId, request);
    }

    @PostMapping("/{assessmentId}/reject")
    @PreAuthorize("hasAnyRole('ADMIN', 'AUTHORITY')")
    public RiskAssessmentSummaryDto reject(
            @PathVariable UUID projectId,
            @PathVariable UUID assessmentId,
            @RequestBody(required = false) RiskReviewDecisionRequest request) {
        return riskService.reject(projectId, assessmentId, request);
    }

    @GetMapping("/{assessmentId}/history")
    public List<EnvironmentalRiskReviewHistory> getHistory(
            @PathVariable UUID projectId,
            @PathVariable UUID assessmentId) {
        return riskService.getHistory(projectId, assessmentId);
    }

    private Object safeAi(UUID projectId, UUID assessmentId) {
        try {
            return riskService.getAiInterpretation(projectId, assessmentId);
        } catch (Exception ex) {
            return Map.of("aiStatus", "UNAVAILABLE");
        }
    }
}
