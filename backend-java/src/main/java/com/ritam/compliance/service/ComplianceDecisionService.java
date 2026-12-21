package com.ritam.compliance.service;

import com.ritam.audit.service.AuditService;
import com.ritam.baseline.entity.SpatialBaseline;
import com.ritam.baseline.repository.SpatialBaselineRepository;
import com.ritam.change.entity.EnvironmentalChangeAssessment;
import com.ritam.change.entity.EnvironmentalChangeMetric;
import com.ritam.change.repository.EnvironmentalChangeAssessmentRepository;
import com.ritam.change.repository.EnvironmentalChangeMetricRepository;
import com.ritam.common.exception.BadRequestException;
import com.ritam.common.exception.ResourceNotFoundException;
import com.ritam.communication.service.CommunicationService;
import com.ritam.compliance.dto.ComplianceDecisionDtos.*;
import com.ritam.compliance.entity.*;
import com.ritam.compliance.repository.*;
import com.ritam.evidence.entity.EvidenceRecord;
import com.ritam.evidence.entity.EvidenceVerificationStatus;
import com.ritam.evidence.repository.EvidenceRecordRepository;
import com.ritam.field.dto.FieldVerificationDtos.CreateInspectionRequest;
import com.ritam.field.entity.EvidenceObligationLink;
import com.ritam.field.repository.EvidenceObligationLinkRepository;
import com.ritam.field.service.FieldVerificationService;
import com.ritam.mitigation.entity.MitigationAction;
import com.ritam.mitigation.repository.MitigationActionRepository;
import com.ritam.obligation.entity.EnvironmentalObligation;
import com.ritam.obligation.entity.ObligationCategory;
import com.ritam.obligation.repository.EnvironmentalObligationRepository;
import com.ritam.project.entity.Project;
import com.ritam.project.service.ProjectService;
import com.ritam.risk.entity.EnvironmentalRiskAssessment;
import com.ritam.risk.entity.ObligationRiskAssessment;
import com.ritam.risk.repository.EnvironmentalRiskAssessmentRepository;
import com.ritam.risk.repository.ObligationRiskAssessmentRepository;
import com.ritam.security.TenantContext;
import com.ritam.treeverification.entity.TreeChangeAnomaly;
import com.ritam.treeverification.entity.TreeVerificationDataset;
import com.ritam.treeverification.repository.TreeChangeAnomalyRepository;
import com.ritam.treeverification.repository.TreeVerificationDatasetRepository;
import lombok.RequiredArgsConstructor;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ComplianceDecisionService {

    private final ProjectService projectService;
    private final EnvironmentalObligationRepository obligationRepository;
    private final MitigationActionRepository mitigationActionRepository;
    private final EvidenceRecordRepository evidenceRecordRepository;
    private final EvidenceObligationLinkRepository evidenceObligationLinkRepository;
    private final SpatialBaselineRepository spatialBaselineRepository;
    private final EnvironmentalChangeAssessmentRepository changeAssessmentRepository;
    private final EnvironmentalChangeMetricRepository changeMetricRepository;
    private final EnvironmentalRiskAssessmentRepository riskAssessmentRepository;
    private final ObligationRiskAssessmentRepository obligationRiskRepository;
    private final ComplianceRuleVersionRepository ruleVersionRepository;
    private final ComplianceAssessmentRepository assessmentRepository;
    private final ComplianceObligationResultRepository resultRepository;
    private final ComplianceEvidenceLinkRepository evidenceLinkRepository;
    private final CorrectiveActionRepository correctiveActionRepository;
    private final ComplianceDecisionHistoryRepository decisionHistoryRepository;
    private final FieldVerificationService fieldVerificationService;
    private final CommunicationService communicationService;
    private final TreeVerificationDatasetRepository treeDatasetRepository;
    private final TreeChangeAnomalyRepository treeAnomalyRepository;
    private final TenantContext tenantContext;
    private final AuditService auditService;

    @Transactional
    public ComplianceAssessmentDto generateAssessment(UUID projectId, GenerateComplianceDecisionRequest req) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        ComplianceRuleVersion ruleVersion = resolveRuleVersion(req != null ? req.ruleVersionLabel() : null);

        List<EnvironmentalObligation> obligations = obligationRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        List<MitigationAction> actions = mitigationActionRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        List<EvidenceRecord> allEvidence = evidenceRecordRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        List<TreeVerificationDataset> treeDatasets = treeDatasetRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        List<TreeChangeAnomaly> treeAnomalies = treeAnomalyRepository.findByProjectIdOrderByCreatedAtDesc(projectId);

        Optional<SpatialBaseline> latestBaseline = spatialBaselineRepository.findByProjectIdOrderByCreatedAtDesc(projectId)
                .stream().filter(b -> "APPROVED".equalsIgnoreCase(b.getStatus())).findFirst();
        Optional<EnvironmentalChangeAssessment> latestChange = changeAssessmentRepository.findByProjectIdOrderByCreatedAtDesc(projectId)
                .stream().filter(c -> "COMPLETED".equalsIgnoreCase(c.getStatus())).findFirst();
        EnvironmentalChangeMetric changeMetric = latestChange.flatMap(c -> changeMetricRepository.findByAssessmentId(c.getId())).orElse(null);

        Optional<EnvironmentalRiskAssessment> latestRisk = riskAssessmentRepository.findByProjectIdOrderByCreatedAtDesc(projectId)
                .stream().findFirst();
        Map<UUID, ObligationRiskAssessment> riskByOb = new HashMap<>();
        latestRisk.ifPresent(r -> obligationRiskRepository.findByRiskAssessmentIdOrderByRiskScoreDesc(r.getId())
                .forEach(ora -> riskByOb.put(ora.getObligationId(), ora)));

        ComplianceAssessment assessment = assessmentRepository.save(ComplianceAssessment.builder()
                .projectId(projectId)
                .organizationId(project.getOrganizationId())
                .ruleVersionId(ruleVersion.getId())
                .overallStatus("PENDING_VERIFICATION")
                .decisionStatus("GENERATED")
                .createdBy(tenantContext.currentUserId())
                .build());

        int compliant = 0, partial = 0, nonCompliant = 0, pending = 0, insufficient = 0, overdue = 0, notAssessable = 0;

        for (EnvironmentalObligation ob : obligations) {
            List<EvidenceRecord> obVerifiedEvidence = resolveVerifiedEvidenceForObligation(ob, allEvidence);
            List<EvidenceRecord> obUnverifiedEvidence = resolveUnverifiedEvidenceForObligation(ob, allEvidence);
            List<MitigationAction> obActions = actions.stream().filter(a -> ob.getId().equals(a.getObligationId())).toList();
            ObligationRiskAssessment riskInfo = riskByOb.get(ob.getId());

            String ruleType;
            Double reqTarget = ob.getRequiredTarget() != null && ob.getRequiredTarget() > 0 ? ob.getRequiredTarget() : null;
            Double verifiedAchievement = null;
            Double calcPct = null;
            String calcMethod = "RULE_BASED_V1";
            String status;
            String evidenceSufficiency = obVerifiedEvidence.isEmpty() ? "INSUFFICIENT_EVIDENCE" : "SUFFICIENT";
            String explanation;

            if (ob.getCategory() == ObligationCategory.COMPENSATORY_AFFORESTATION
                    || ob.getCategory() == ObligationCategory.TREE_PLANTATION) {
                ruleType = "THRESHOLD_AND_PERCENTAGE";
                if (reqTarget == null) {
                    status = "NOT_ASSESSABLE";
                    explanation = "Required plantation target is missing; cannot assess numerically.";
                } else {
                    double planted = obActions.stream().mapToDouble(a -> a.getVerifiedQuantity() != null ? a.getVerifiedQuantity() : 0.0).sum();
                    verifiedAchievement = planted;
                    calcPct = round2((planted / reqTarget) * 100.0);
                    calcMethod = "(verified_planted / required_target) * 100";
                    if (planted == 0 && obVerifiedEvidence.isEmpty()) {
                        status = obUnverifiedEvidence.isEmpty() ? "INSUFFICIENT_EVIDENCE" : "PENDING_VERIFICATION";
                        explanation = "No authority-verified plantation evidence available yet (missing evidence is not non-compliance).";
                    } else if (calcPct >= ruleVersion.getDefaultPlantationThresholdPct()) {
                        status = "COMPLIANT";
                        explanation = String.format("Verified %.0f / %.0f %s (%.1f%%).", planted, reqTarget, ob.getTargetUnit(), calcPct);
                    } else if (calcPct > 0) {
                        status = (ob.getDeadline() != null && ob.getDeadline().isBefore(OffsetDateTime.now()))
                                ? "NON_COMPLIANT" : "PARTIALLY_COMPLIANT";
                        explanation = String.format("Verified %.0f / %.0f %s (%.1f%%).", planted, reqTarget, ob.getTargetUnit(), calcPct);
                    } else {
                        status = "PENDING_VERIFICATION";
                        explanation = "Awaiting verified plantation achievement.";
                    }
                }
            } else if (ob.getCategory() == ObligationCategory.TREE_SURVIVAL) {
                ruleType = "SURVIVAL_PERCENTAGE";
                double planted = obActions.stream().mapToDouble(a -> a.getVerifiedQuantity() != null ? a.getVerifiedQuantity() : 0.0).sum();
                double surviving = obActions.stream().mapToDouble(a -> a.getSurvivingQuantity() != null ? a.getSurvivingQuantity() : 0.0).sum();
                double reqSurv = extractDoubleCriterion(ob.getComplianceCriteriaJson(), "required_survival_pct",
                        ruleVersion.getDefaultSurvivalThresholdPct());
                reqTarget = reqSurv;
                if (planted <= 0) {
                    status = obUnverifiedEvidence.isEmpty() ? "INSUFFICIENT_EVIDENCE" : "PENDING_VERIFICATION";
                    explanation = "No verified planted baseline count available for survival calculation.";
                } else {
                    calcPct = round2((surviving / planted) * 100.0);
                    verifiedAchievement = calcPct;
                    calcMethod = "(surviving_trees / verified_planted_trees) * 100";
                    if (obVerifiedEvidence.isEmpty()) {
                        status = "PENDING_VERIFICATION";
                        explanation = String.format("Preliminary survival %.1f%% requires authority-verified field evidence.", calcPct);
                    } else if (calcPct >= reqSurv) {
                        status = "COMPLIANT";
                        explanation = String.format("Survival rate %.1f%% meets required %.1f%%.", calcPct, reqSurv);
                    } else {
                        status = "NON_COMPLIANT";
                        explanation = String.format("Survival rate %.1f%% is below required %.1f%%.", calcPct, reqSurv);
                    }
                }
            } else if (ob.getCategory() == ObligationCategory.VEGETATION_CONSERVATION
                    || ob.getCategory() == ObligationCategory.LAND_RESTORATION) {
                ruleType = "SPATIAL_AND_FIELD_EVIDENCE";
                if (latestChange.isEmpty() && obVerifiedEvidence.isEmpty()) {
                    status = "INSUFFICIENT_EVIDENCE";
                    explanation = "Neither Phase 5 satellite change assessment nor verified field evidence is available.";
                } else if (changeMetric != null && changeMetric.getDeclinePct() != null && changeMetric.getDeclinePct() > 10.0
                        && obVerifiedEvidence.isEmpty()) {
                    status = "PENDING_VERIFICATION";
                    explanation = String.format("Phase 5 observed %.1f%% vegetation decline; field verification required before compliance ruling.",
                            changeMetric.getDeclinePct());
                } else if (!obVerifiedEvidence.isEmpty()) {
                    status = "COMPLIANT";
                    explanation = "Verified field evidence confirms vegetation protection/restoration status.";
                } else {
                    status = "PENDING_VERIFICATION";
                    explanation = "Awaiting ground-level verification evidence.";
                }
                // Incorporate Detectree2 temporal anomalies without overriding verified field decisions
                boolean hasUnresolvedLoss = treeAnomalies.stream().anyMatch(a ->
                        "POTENTIAL_TREE_LOSS_CLUSTER".equals(a.getAnomalyType())
                                && Set.of("PENDING_REVIEW", "FIELD_VERIFICATION_REQUIRED").contains(a.getVerificationStatus()));
                boolean hasConfirmedLoss = treeAnomalies.stream().anyMatch(a ->
                        "CONFIRMED_LOSS".equals(a.getVerificationStatus()));
                boolean hasUnsupportedTreeImagery = treeDatasets.stream().anyMatch(d ->
                        "UNSUPPORTED_RESOLUTION".equals(d.getImageryQualityStatus()));
                if (hasConfirmedLoss) {
                    status = "NON_COMPLIANT";
                    explanation = "Authority-verified Detectree2 loss anomaly confirms vegetation/tree loss within obligation scope.";
                } else if (hasUnresolvedLoss && "COMPLIANT".equals(status)) {
                    status = "PENDING_VERIFICATION";
                    explanation = "Detectree2 identified potential crown loss cluster; awaiting field verification.";
                } else if (hasUnsupportedTreeImagery && "INSUFFICIENT_EVIDENCE".equals(status)) {
                    explanation += " (Uploaded satellite/low-res imagery is ineligible for individual crown counting.)";
                }
            } else {
                ruleType = "EVIDENCE_PRESENCE";
                if (!obVerifiedEvidence.isEmpty()) {
                    status = "COMPLIANT";
                    explanation = "Authority-verified supporting evidence satisfies requirement.";
                } else if (!obUnverifiedEvidence.isEmpty()) {
                    status = "PENDING_VERIFICATION";
                    explanation = "Submitted evidence is pending authority verification.";
                } else if (ob.getDeadline() != null && ob.getDeadline().isBefore(OffsetDateTime.now())) {
                    status = "OVERDUE";
                    explanation = "Deadline passed without verified compliance evidence.";
                } else {
                    status = "INSUFFICIENT_EVIDENCE";
                    explanation = "No verified evidence submitted yet (missing evidence is not non-compliance).";
                }
            }

            if (ob.getDeadline() != null && ob.getDeadline().isBefore(OffsetDateTime.now())
                    && ("PENDING_VERIFICATION".equals(status) || "INSUFFICIENT_EVIDENCE".equals(status))) {
                status = "OVERDUE";
            }

            switch (status) {
                case "COMPLIANT" -> compliant++;
                case "PARTIALLY_COMPLIANT" -> partial++;
                case "NON_COMPLIANT" -> nonCompliant++;
                case "PENDING_VERIFICATION" -> pending++;
                case "INSUFFICIENT_EVIDENCE" -> insufficient++;
                case "OVERDUE" -> overdue++;
                default -> notAssessable++;
            }

            resultRepository.save(ComplianceObligationResult.builder()
                    .complianceAssessmentId(assessment.getId())
                    .projectId(projectId)
                    .obligationId(ob.getId())
                    .ruleType(ruleType)
                    .requiredTarget(reqTarget)
                    .targetUnit(ob.getTargetUnit())
                    .verifiedAchievement(verifiedAchievement)
                    .calculatedPct(calcPct)
                    .calculationMethod(calcMethod)
                    .complianceStatus(status)
                    .evidenceSufficiency(evidenceSufficiency)
                    .riskCategory(riskInfo != null ? riskInfo.getRiskCategory() : null)
                    .deadline(ob.getDeadline())
                    .explanation(explanation)
                    .build());

            for (EvidenceRecord ev : obVerifiedEvidence) {
                evidenceLinkRepository.save(ComplianceEvidenceLink.builder()
                        .complianceAssessmentId(assessment.getId())
                        .obligationId(ob.getId())
                        .evidenceSourcePhase("PHASE_7_FIELD_VAULT")
                        .evidenceType(ev.getEvidenceType() != null ? ev.getEvidenceType() : "FIELD_EVIDENCE")
                        .referenceId(ev.getId().toString())
                        .verificationStatus(ev.getVerificationStatus().name())
                        .provenanceNote("Authority-verified evidence record")
                        .build());
            }
            latestBaseline.ifPresent(b -> evidenceLinkRepository.save(ComplianceEvidenceLink.builder()
                    .complianceAssessmentId(assessment.getId())
                    .obligationId(ob.getId())
                    .evidenceSourcePhase("PHASE_3_BASELINE")
                    .evidenceType("SPATIAL_BASELINE")
                    .referenceId(b.getId().toString())
                    .verificationStatus(b.getStatus())
                    .provenanceNote("Approved spatial baseline")
                    .build()));
            latestChange.ifPresent(c -> evidenceLinkRepository.save(ComplianceEvidenceLink.builder()
                    .complianceAssessmentId(assessment.getId())
                    .obligationId(ob.getId())
                    .evidenceSourcePhase("PHASE_5_CHANGE_DETECTION")
                    .evidenceType("ENVIRONMENTAL_CHANGE_ASSESSMENT")
                    .referenceId(c.getId().toString())
                    .verificationStatus(c.getReviewStatus())
                    .provenanceNote("Phase 5 satellite change assessment")
                    .build()));
        }

        int total = obligations.size();
        String overallStatus;
        if (total == 0) {
            overallStatus = "NOT_ASSESSABLE";
        } else if (nonCompliant > 0) {
            overallStatus = "NON_COMPLIANT";
        } else if (overdue > 0) {
            overallStatus = "OVERDUE";
        } else if (partial > 0) {
            overallStatus = "PARTIALLY_COMPLIANT";
        } else if (insufficient == total) {
            overallStatus = "INSUFFICIENT_EVIDENCE";
        } else if (compliant == total) {
            overallStatus = "COMPLIANT";
        } else {
            overallStatus = "PENDING_VERIFICATION";
        }

        assessment.setOverallStatus(overallStatus);
        assessment.setTotalObligations(total);
        assessment.setCompliantCount(compliant);
        assessment.setPartiallyCompliantCount(partial);
        assessment.setNonCompliantCount(nonCompliant);
        assessment.setPendingVerificationCount(pending);
        assessment.setInsufficientEvidenceCount(insufficient);
        assessment.setOverdueCount(overdue);
        assessment.setNotAssessableCount(notAssessable);
        assessmentRepository.save(assessment);

        decisionHistoryRepository.save(ComplianceDecisionHistory.builder()
                .complianceAssessmentId(assessment.getId())
                .projectId(projectId)
                .organizationId(project.getOrganizationId())
                .action("GENERATED")
                .previousDecisionStatus(null)
                .newDecisionStatus("GENERATED")
                .reviewerId(tenantContext.currentUserId())
                .comments("Deterministic preliminary compliance assessment generated")
                .build());

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "COMPLIANCE_DECISION_GENERATED", "ComplianceAssessment", assessment.getId().toString(),
                Map.of("overall_status", overallStatus, "total_obligations", total));

        return toDto(assessment);
    }

    @Transactional
    public ComplianceAssessmentDto applyAuthorityDecision(UUID projectId, UUID assessmentId, AuthorityDecisionRequest req) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        ComplianceAssessment assessment = getAssessmentAuthorized(projectId, assessmentId);
        String nextStatus = req.decisionStatus() != null ? req.decisionStatus().toUpperCase() : "UNDER_REVIEW";
        String prev = assessment.getDecisionStatus();

        assessment.setDecisionStatus(nextStatus);
        assessment.setReviewedBy(tenantContext.currentUserId());
        assessment.setReviewedAt(OffsetDateTime.now());
        assessment.setAuthorityComments(req.comments());
        assessmentRepository.save(assessment);

        decisionHistoryRepository.save(ComplianceDecisionHistory.builder()
                .complianceAssessmentId(assessmentId)
                .projectId(projectId)
                .organizationId(project.getOrganizationId())
                .action("AUTHORITY_DECISION")
                .previousDecisionStatus(prev)
                .newDecisionStatus(nextStatus)
                .reviewerId(tenantContext.currentUserId())
                .comments(req.comments())
                .build());

        // Bidirectional Phase 8 -> Phase 7: auto-create field inspection if requested for evidence gaps
        if (Boolean.TRUE.equals(req.createFieldInspectionForGaps())
                || "ADDITIONAL_EVIDENCE_REQUIRED".equals(nextStatus)) {
            List<ComplianceObligationResult> gaps = resultRepository.findByComplianceAssessmentId(assessmentId).stream()
                    .filter(r -> "INSUFFICIENT_EVIDENCE".equals(r.getComplianceStatus())
                            || "PENDING_VERIFICATION".equals(r.getComplianceStatus()))
                    .toList();
            for (ComplianceObligationResult gap : gaps) {
                fieldVerificationService.createInspection(projectId, new CreateInspectionRequest(
                        "Compliance Evidence Gap Verification",
                        "Requested from Phase 8 compliance review: " + (req.comments() != null ? req.comments() : gap.getExplanation()),
                        gap.getObligationId(), null, null, null, null, null,
                        "HIGH", "MODERATE", OffsetDateTime.now().plusDays(14)
                ));
            }
        }

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "COMPLIANCE_DECISION_" + nextStatus, "ComplianceAssessment", assessmentId.toString(),
                Map.of("previous_decision", prev, "new_decision", nextStatus));

        if ("APPROVED".equals(nextStatus) || "REJECTED".equals(nextStatus)) {
            communicationService.createNotificationIfAbsent(
                    projectId,
                    project.getOrganizationId(),
                    "COMPLIANCE_DECISION_" + nextStatus,
                    "Compliance Decision " + nextStatus + ": " + project.getName(),
                    "Phase 8 compliance assessment " + assessmentId + " was " + nextStatus + ".",
                    "ComplianceAssessment",
                    assessmentId.toString()
            );
        }
        return toDto(assessment);
    }

    @Transactional
    public CorrectiveAction createCorrectiveAction(UUID projectId, UUID assessmentId, CreateCorrectiveActionRequest req) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        getAssessmentAuthorized(projectId, assessmentId);
        return correctiveActionRepository.save(CorrectiveAction.builder()
                .complianceAssessmentId(assessmentId)
                .projectId(projectId)
                .organizationId(project.getOrganizationId())
                .obligationId(req.obligationId())
                .title(req.title())
                .description(req.description())
                .assignedTo(req.assignedTo())
                .dueDate(req.dueDate())
                .status("OPEN")
                .build());
    }

    @Transactional
    public CorrectiveAction updateCorrectiveAction(UUID projectId, UUID actionId, UpdateCorrectiveActionRequest req) {
        projectService.getProjectEntityAuthorized(projectId);
        CorrectiveAction action = correctiveActionRepository.findById(actionId)
                .filter(a -> a.getProjectId().equals(projectId))
                .orElseThrow(() -> new ResourceNotFoundException("Corrective action not found"));
        if (req.status() == null || req.status().isBlank()) {
            throw new BadRequestException("status is required");
        }
        action.setStatus(req.status().toUpperCase());
        return correctiveActionRepository.save(action);
    }

    @Transactional(readOnly = true)
    public List<ComplianceAssessmentDto> listAssessments(UUID projectId) {
        projectService.getProjectEntityAuthorized(projectId);
        return assessmentRepository.findByProjectIdOrderByCreatedAtDesc(projectId).stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public List<ComplianceObligationDetailDto> getObligationResults(UUID projectId, UUID assessmentId) {
        projectService.getProjectEntityAuthorized(projectId);
        getAssessmentAuthorized(projectId, assessmentId);
        Map<UUID, EnvironmentalObligation> obMap = new HashMap<>();
        obligationRepository.findByProjectIdOrderByCreatedAtDesc(projectId).forEach(o -> obMap.put(o.getId(), o));
        return resultRepository.findByComplianceAssessmentId(assessmentId).stream()
                .map(r -> {
                    EnvironmentalObligation ob = obMap.get(r.getObligationId());
                    return new ComplianceObligationDetailDto(
                            r.getId(), r.getObligationId(),
                            ob != null ? ob.getDescription() : "",
                            ob != null ? ob.getCategory().name() : "",
                            r.getRuleType(), r.getRequiredTarget(), r.getTargetUnit(),
                            r.getVerifiedAchievement(), r.getCalculatedPct(), r.getCalculationMethod(),
                            r.getComplianceStatus(), r.getEvidenceSufficiency(), r.getRiskCategory(),
                            r.getDeadline(), r.getExplanation()
                    );
                }).toList();
    }

    @Transactional(readOnly = true)
    public List<ComplianceEvidenceLink> getEvidenceLinks(UUID projectId, UUID assessmentId) {
        projectService.getProjectEntityAuthorized(projectId);
        getAssessmentAuthorized(projectId, assessmentId);
        return evidenceLinkRepository.findByComplianceAssessmentId(assessmentId);
    }

    @Transactional(readOnly = true)
    public List<CorrectiveAction> getCorrectiveActions(UUID projectId, UUID assessmentId) {
        projectService.getProjectEntityAuthorized(projectId);
        getAssessmentAuthorized(projectId, assessmentId);
        return correctiveActionRepository.findByComplianceAssessmentId(assessmentId);
    }

    @Transactional(readOnly = true)
    public List<ComplianceDecisionHistory> getHistory(UUID projectId, UUID assessmentId) {
        projectService.getProjectEntityAuthorized(projectId);
        getAssessmentAuthorized(projectId, assessmentId);
        return decisionHistoryRepository.findByComplianceAssessmentIdOrderByCreatedAtDesc(assessmentId);
    }

    @Transactional(readOnly = true)
    public byte[] exportCompliancePdf(UUID projectId, UUID assessmentId) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        ComplianceAssessment a = getAssessmentAuthorized(projectId, assessmentId);
        List<ComplianceObligationDetailDto> rows = getObligationResults(projectId, assessmentId);

        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);

            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                float y = 780f;
                cs.beginText();
                cs.setFont(bold, 15);
                cs.newLineAtOffset(50, y);
                cs.showText("RITAM - Phase 8 Obligation Compliance Decision Report");
                cs.endText();

                y -= 26;
                String[] headerLines = {
                        "Project: " + project.getName(),
                        "Overall Status: " + a.getOverallStatus() + " | Authority Decision: " + a.getDecisionStatus(),
                        "Obligations: " + a.getTotalObligations() + " | Compliant: " + a.getCompliantCount()
                                + " | Partial: " + a.getPartiallyCompliantCount()
                                + " | Non-Compliant: " + a.getNonCompliantCount()
                                + " | Insufficient: " + a.getInsufficientEvidenceCount(),
                        "Generated At: " + OffsetDateTime.now()
                };
                for (String line : headerLines) {
                    cs.beginText();
                    cs.setFont(regular, 10);
                    cs.newLineAtOffset(50, y);
                    cs.showText(line);
                    cs.endText();
                    y -= 16;
                }

                y -= 12;
                for (ComplianceObligationDetailDto row : rows) {
                    if (y < 70) break;
                    String summary = String.format("[%s] %s -> %s (%s)",
                            row.category(),
                            row.obligationDescription().length() > 45 ? row.obligationDescription().substring(0, 45) + "..." : row.obligationDescription(),
                            row.complianceStatus(),
                            row.evidenceSufficiency());
                    cs.beginText();
                    cs.setFont(regular, 9);
                    cs.newLineAtOffset(50, y);
                    cs.showText(summary.replaceAll("[^\\x20-\\x7E]", " "));
                    cs.endText();
                    y -= 14;
                }
            }
            doc.save(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to generate compliance PDF report", ex);
        }
    }

    private List<EvidenceRecord> resolveVerifiedEvidenceForObligation(EnvironmentalObligation ob, List<EvidenceRecord> all) {
        Set<UUID> linkedIds = new HashSet<>();
        for (EvidenceObligationLink link : evidenceObligationLinkRepository.findByObligationId(ob.getId())) {
            linkedIds.add(link.getEvidenceRecordId());
        }
        return all.stream()
                .filter(e -> e.getVerificationStatus() == EvidenceVerificationStatus.VERIFIED)
                .filter(e -> ob.getId().equals(e.getObligationId()) || linkedIds.contains(e.getId()))
                .toList();
    }

    private List<EvidenceRecord> resolveUnverifiedEvidenceForObligation(EnvironmentalObligation ob, List<EvidenceRecord> all) {
        Set<UUID> linkedIds = new HashSet<>();
        for (EvidenceObligationLink link : evidenceObligationLinkRepository.findByObligationId(ob.getId())) {
            linkedIds.add(link.getEvidenceRecordId());
        }
        return all.stream()
                .filter(e -> e.getVerificationStatus() != EvidenceVerificationStatus.VERIFIED
                        && e.getVerificationStatus() != EvidenceVerificationStatus.REJECTED)
                .filter(e -> ob.getId().equals(e.getObligationId()) || linkedIds.contains(e.getId()))
                .toList();
    }

    private ComplianceRuleVersion resolveRuleVersion(String label) {
        if (label != null && !label.isBlank()) {
            return ruleVersionRepository.findByVersionLabel(label)
                    .orElseThrow(() -> new ResourceNotFoundException("Rule version not found: " + label));
        }
        return ruleVersionRepository.findFirstByIsActiveTrueOrderByCreatedAtDesc()
                .orElseGet(() -> ruleVersionRepository.save(ComplianceRuleVersion.builder()
                        .versionLabel("v1.0-moefcc-default")
                        .isActive(true)
                        .build()));
    }

    private ComplianceAssessment getAssessmentAuthorized(UUID projectId, UUID assessmentId) {
        return assessmentRepository.findById(assessmentId)
                .filter(a -> a.getProjectId().equals(projectId))
                .orElseThrow(() -> new ResourceNotFoundException("Compliance assessment not found"));
    }

    private static double extractDoubleCriterion(Map<String, Object> criteria, String key, double fallback) {
        if (criteria != null && criteria.get(key) instanceof Number n) {
            return n.doubleValue();
        }
        return fallback;
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private ComplianceAssessmentDto toDto(ComplianceAssessment a) {
        return new ComplianceAssessmentDto(
                a.getId(), a.getProjectId(), a.getRuleVersionId(),
                a.getOverallStatus(), a.getDecisionStatus(),
                a.getTotalObligations(), a.getCompliantCount(), a.getPartiallyCompliantCount(),
                a.getNonCompliantCount(), a.getPendingVerificationCount(),
                a.getInsufficientEvidenceCount(), a.getOverdueCount(), a.getNotAssessableCount(),
                a.getReviewedAt(), a.getAuthorityComments(), a.getCreatedAt()
        );
    }
}
