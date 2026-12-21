package com.ritam.field.controller;

import com.ritam.evidence.dto.EvidenceDtos.EvidenceResponse;
import com.ritam.field.dto.FieldVerificationDtos.*;
import com.ritam.field.entity.EvidenceObligationLink;
import com.ritam.field.entity.EvidenceValidationResult;
import com.ritam.field.entity.EvidenceVerificationHistory;
import com.ritam.field.service.FieldVerificationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class FieldVerificationController {

    private final FieldVerificationService fieldService;

    @PostMapping("/api/v1/projects/{projectId}/field-inspections")
    @ResponseStatus(HttpStatus.CREATED)
    public InspectionDto createInspection(
            @PathVariable UUID projectId,
            @Valid @RequestBody CreateInspectionRequest request) {
        return fieldService.createInspection(projectId, request);
    }

    @GetMapping("/api/v1/projects/{projectId}/field-inspections")
    public List<InspectionDto> listInspections(@PathVariable UUID projectId) {
        return fieldService.listInspections(projectId);
    }

    @PostMapping("/api/v1/projects/{projectId}/field-inspections/{inspectionId}/assign")
    @PreAuthorize("hasAnyRole('ADMIN', 'AUTHORITY')")
    public InspectionDto assignInspector(
            @PathVariable UUID projectId,
            @PathVariable UUID inspectionId,
            @RequestBody AssignInspectorRequest request) {
        return fieldService.assignInspector(projectId, inspectionId, request.inspectorId());
    }

    @PatchMapping("/api/v1/projects/{projectId}/field-inspections/{inspectionId}/status")
    public InspectionDto updateStatus(
            @PathVariable UUID projectId,
            @PathVariable UUID inspectionId,
            @RequestBody InspectionStatusRequest request) {
        return fieldService.updateInspectionStatus(projectId, inspectionId, request);
    }

    @GetMapping("/api/v1/projects/{projectId}/evidence-vault")
    public List<EvidenceResponse> searchVault(
            @PathVariable UUID projectId,
            @RequestParam(required = false) String evidenceType,
            @RequestParam(required = false) String verificationStatus,
            @RequestParam(required = false) UUID obligationId) {
        return fieldService.searchVault(projectId, evidenceType, verificationStatus, obligationId);
    }

    @PostMapping("/api/v1/evidence/{evidenceId}/validate")
    public EvidenceValidationResult validateEvidence(
            @PathVariable UUID evidenceId,
            @RequestParam(required = false) UUID inspectionId) {
        return fieldService.validateEvidence(evidenceId, inspectionId);
    }

    @GetMapping("/api/v1/evidence/{evidenceId}/validation")
    public EvidenceValidationResult getValidation(@PathVariable UUID evidenceId) {
        return fieldService.getValidationResult(evidenceId).orElse(null);
    }

    @PostMapping("/api/v1/evidence/{evidenceId}/vision-analyze")
    public VisionAnalysisSummaryDto runVisionAnalysis(
            @PathVariable UUID evidenceId,
            @RequestParam(required = false) Double confidenceThreshold) {
        return fieldService.runVisionAnalysis(evidenceId, confidenceThreshold);
    }

    @GetMapping("/api/v1/evidence/{evidenceId}/vision-analysis")
    public VisionAnalysisSummaryDto getVisionAnalysis(@PathVariable UUID evidenceId) {
        return fieldService.getVisionAnalysis(evidenceId);
    }

    @PostMapping("/api/v1/evidence/{evidenceId}/link-obligation")
    public EvidenceObligationLink linkObligation(
            @PathVariable UUID evidenceId,
            @RequestBody LinkObligationRequest request) {
        return fieldService.linkEvidenceToObligation(evidenceId, request);
    }

    @PostMapping("/api/v1/evidence/{evidenceId}/authority-review")
    @PreAuthorize("hasAnyRole('ADMIN', 'AUTHORITY')")
    public EvidenceResponse reviewEvidence(
            @PathVariable UUID evidenceId,
            @RequestBody EvidenceReviewRequest request) {
        return fieldService.reviewEvidence(evidenceId, request);
    }

    @GetMapping("/api/v1/evidence/{evidenceId}/history")
    public List<EvidenceVerificationHistory> getHistory(@PathVariable UUID evidenceId) {
        return fieldService.getVerificationHistory(evidenceId);
    }
}
