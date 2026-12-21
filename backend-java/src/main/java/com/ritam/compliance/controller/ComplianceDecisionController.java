package com.ritam.compliance.controller;

import com.ritam.compliance.dto.ComplianceDecisionDtos.*;
import com.ritam.compliance.entity.ComplianceDecisionHistory;
import com.ritam.compliance.entity.ComplianceEvidenceLink;
import com.ritam.compliance.entity.CorrectiveAction;
import com.ritam.compliance.service.ComplianceDecisionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/projects/{projectId}/compliance-decisions")
@RequiredArgsConstructor
public class ComplianceDecisionController {

    private final ComplianceDecisionService decisionService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ComplianceAssessmentDto generate(
            @PathVariable UUID projectId,
            @RequestBody(required = false) GenerateComplianceDecisionRequest request) {
        return decisionService.generateAssessment(projectId, request);
    }

    @GetMapping
    public List<ComplianceAssessmentDto> list(@PathVariable UUID projectId) {
        return decisionService.listAssessments(projectId);
    }

    @GetMapping("/{assessmentId}/obligations")
    public List<ComplianceObligationDetailDto> getObligations(
            @PathVariable UUID projectId, @PathVariable UUID assessmentId) {
        return decisionService.getObligationResults(projectId, assessmentId);
    }

    @GetMapping("/{assessmentId}/evidence")
    public List<ComplianceEvidenceLink> getEvidence(
            @PathVariable UUID projectId, @PathVariable UUID assessmentId) {
        return decisionService.getEvidenceLinks(projectId, assessmentId);
    }

    @PostMapping("/{assessmentId}/decide")
    @PreAuthorize("hasAnyRole('ADMIN', 'AUTHORITY')")
    public ComplianceAssessmentDto decide(
            @PathVariable UUID projectId,
            @PathVariable UUID assessmentId,
            @RequestBody AuthorityDecisionRequest request) {
        return decisionService.applyAuthorityDecision(projectId, assessmentId, request);
    }

    @PostMapping("/{assessmentId}/corrective-actions")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'AUTHORITY')")
    public CorrectiveAction createCorrectiveAction(
            @PathVariable UUID projectId,
            @PathVariable UUID assessmentId,
            @RequestBody CreateCorrectiveActionRequest request) {
        return decisionService.createCorrectiveAction(projectId, assessmentId, request);
    }

    @GetMapping("/{assessmentId}/corrective-actions")
    public List<CorrectiveAction> listCorrectiveActions(
            @PathVariable UUID projectId, @PathVariable UUID assessmentId) {
        return decisionService.getCorrectiveActions(projectId, assessmentId);
    }

    @PatchMapping("/corrective-actions/{actionId}")
    public CorrectiveAction updateCorrectiveAction(
            @PathVariable UUID projectId,
            @PathVariable UUID actionId,
            @RequestBody UpdateCorrectiveActionRequest request) {
        return decisionService.updateCorrectiveAction(projectId, actionId, request);
    }

    @GetMapping("/{assessmentId}/history")
    public List<ComplianceDecisionHistory> getHistory(
            @PathVariable UUID projectId, @PathVariable UUID assessmentId) {
        return decisionService.getHistory(projectId, assessmentId);
    }

    @GetMapping("/{assessmentId}/report.pdf")
    public ResponseEntity<byte[]> exportPdf(
            @PathVariable UUID projectId, @PathVariable UUID assessmentId) {
        byte[] pdf = decisionService.exportCompliancePdf(projectId, assessmentId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"ritam-compliance-" + assessmentId + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }
}
