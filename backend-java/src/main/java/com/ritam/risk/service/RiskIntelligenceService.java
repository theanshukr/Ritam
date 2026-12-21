package com.ritam.risk.service;

import com.ritam.audit.service.AuditService;
import com.ritam.change.entity.EnvironmentalChangeAssessment;
import com.ritam.change.entity.EnvironmentalChangeMetric;
import com.ritam.change.entity.EnvironmentalChangeZone;
import com.ritam.change.repository.EnvironmentalChangeAssessmentRepository;
import com.ritam.change.repository.EnvironmentalChangeMetricRepository;
import com.ritam.change.repository.EnvironmentalChangeZoneRepository;
import com.ritam.common.exception.BadRequestException;
import com.ritam.common.exception.ResourceNotFoundException;
import com.ritam.evidence.entity.EvidenceRecord;
import com.ritam.evidence.entity.EvidenceVerificationStatus;
import com.ritam.evidence.repository.EvidenceRecordRepository;
import com.ritam.integration.ai.QwenIntelligenceClient;
import com.ritam.mitigation.entity.MitigationAction;
import com.ritam.mitigation.repository.MitigationActionRepository;
import com.ritam.obligation.entity.EnvironmentalObligation;
import com.ritam.obligation.entity.ObligationCategory;
import com.ritam.obligation.repository.EnvironmentalObligationRepository;
import com.ritam.project.entity.Project;
import com.ritam.project.service.ProjectService;
import com.ritam.risk.dto.RiskDtos.*;
import com.ritam.risk.entity.*;
import com.ritam.risk.repository.*;
import com.ritam.security.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class RiskIntelligenceService {

    private final ProjectService projectService;
    private final EnvironmentalObligationRepository obligationRepository;
    private final MitigationActionRepository mitigationActionRepository;
    private final EvidenceRecordRepository evidenceRecordRepository;
    private final com.ritam.field.repository.EvidenceObligationLinkRepository fieldEvidenceLinkRepository;
    private final EnvironmentalChangeAssessmentRepository changeAssessmentRepository;
    private final EnvironmentalChangeMetricRepository changeMetricRepository;
    private final EnvironmentalChangeZoneRepository changeZoneRepository;
    private final RiskScoringConfigurationRepository scoringConfigRepository;
    private final EnvironmentalRiskAssessmentRepository riskAssessmentRepository;
    private final ObligationRiskAssessmentRepository obligationRiskRepository;
    private final ObligationEvidenceLinkRepository evidenceLinkRepository;
    private final ObligationFulfilmentMetricRepository fulfilmentMetricRepository;
    private final EnvironmentalRiskFactorRepository riskFactorRepository;
    private final EnvironmentalRiskAlertRepository alertRepository;
    private final EnvironmentalRiskRecommendationRepository recommendationRepository;
    private final EnvironmentalRiskAiInterpretationRepository aiInterpretationRepository;
    private final EnvironmentalRiskReviewHistoryRepository reviewHistoryRepository;
    private final QwenIntelligenceClient qwenIntelligenceClient;
    private final TenantContext tenantContext;
    private final AuditService auditService;

    @Transactional
    public RiskAssessmentSummaryDto createAndCalculate(UUID projectId, CreateRiskAssessmentRequest req) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        RiskScoringConfiguration config = resolveScoringConfig(req != null ? req.scoringConfigVersion() : null);

        UUID changeAssessmentId = req != null ? req.changeAssessmentId() : null;
        if (changeAssessmentId == null) {
            changeAssessmentId = changeAssessmentRepository.findByProjectIdOrderByCreatedAtDesc(projectId)
                    .stream()
                    .filter(a -> "COMPLETED".equals(a.getStatus()))
                    .map(EnvironmentalChangeAssessment::getId)
                    .findFirst()
                    .orElse(null);
        }

        EnvironmentalRiskAssessment assessment = riskAssessmentRepository.save(EnvironmentalRiskAssessment.builder()
                .projectId(projectId)
                .organizationId(project.getOrganizationId())
                .scoringConfigId(config.getId())
                .changeAssessmentId(changeAssessmentId)
                .status("DRAFT")
                .reviewStatus("PENDING_REVIEW")
                .createdBy(tenantContext.currentUserId())
                .build());

        return calculateAssessmentInternal(project, assessment, config);
    }

    @Transactional
    public RiskAssessmentSummaryDto recalculate(UUID projectId, UUID assessmentId) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        EnvironmentalRiskAssessment assessment = getAssessmentAuthorized(projectId, assessmentId);
        RiskScoringConfiguration config = scoringConfigRepository.findById(assessment.getScoringConfigId())
                .orElseGet(() -> resolveScoringConfig(null));
        return calculateAssessmentInternal(project, assessment, config);
    }

    private RiskAssessmentSummaryDto calculateAssessmentInternal(
            Project project,
            EnvironmentalRiskAssessment assessment,
            RiskScoringConfiguration config
    ) {
        UUID assessmentId = assessment.getId();
        obligationRiskRepository.deleteByRiskAssessmentId(assessmentId);
        evidenceLinkRepository.deleteByRiskAssessmentId(assessmentId);
        fulfilmentMetricRepository.deleteByRiskAssessmentId(assessmentId);
        riskFactorRepository.deleteByRiskAssessmentId(assessmentId);
        recommendationRepository.deleteByRiskAssessmentId(assessmentId);
        riskAssessmentRepository.flush();

        UUID projectId = project.getId();
        List<EnvironmentalObligation> obligations = obligationRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        List<MitigationAction> actions = mitigationActionRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        List<EvidenceRecord> allEvidence = evidenceRecordRepository.findByProjectIdOrderByCreatedAtDesc(projectId);

        EnvironmentalChangeAssessment changeAssessment = assessment.getChangeAssessmentId() != null
                ? changeAssessmentRepository.findById(assessment.getChangeAssessmentId()).orElse(null)
                : null;
        EnvironmentalChangeMetric changeMetric = changeAssessment != null
                ? changeMetricRepository.findByAssessmentId(changeAssessment.getId()).orElse(null)
                : null;
        List<EnvironmentalChangeZone> changeZones = changeAssessment != null
                ? changeZoneRepository.findByAssessmentIdOrderByEstimatedAreaHaDesc(changeAssessment.getId())
                : List.of();

        int criticalCount = 0;
        int highCount = 0;
        int overdueCount = 0;
        int insufficientCount = 0;
        double scoreSum = 0.0;
        double completenessSum = 0.0;
        Set<String> projectUnavailable = new LinkedHashSet<>();

        List<Map<String, Object>> obligationPayloads = new ArrayList<>();

        for (EnvironmentalObligation ob : obligations) {
            ObligationEvaluation eval = evaluateObligation(
                    project, assessment, config, ob, actions, allEvidence, changeAssessment, changeMetric, changeZones);

            obligationRiskRepository.save(eval.riskRecord());
            if (eval.fulfilmentMetric() != null) {
                fulfilmentMetricRepository.save(eval.fulfilmentMetric());
            }
            for (ObligationEvidenceLink link : eval.evidenceLinks()) {
                evidenceLinkRepository.save(link);
            }
            for (EnvironmentalRiskFactor factor : eval.riskFactors()) {
                riskFactorRepository.save(factor);
            }
            for (EnvironmentalRiskRecommendation rec : eval.recommendations()) {
                recommendationRepository.save(rec);
            }

            scoreSum += eval.riskRecord().getRiskScore();
            if ("CRITICAL".equals(eval.riskRecord().getRiskCategory())) criticalCount++;
            if ("HIGH".equals(eval.riskRecord().getRiskCategory())) highCount++;
            if ("OVERDUE".equals(eval.riskRecord().getFulfilmentStatus())) overdueCount++;
            if ("INSUFFICIENT_EVIDENCE".equals(eval.riskRecord().getEvidenceSufficiency())) insufficientCount++;
            projectUnavailable.addAll(eval.riskRecord().getUnavailableDimensionsJson());

            int availableDims = eval.riskRecord().getDimensionScoresJson().size();
            completenessSum += (availableDims * 100.0) / 6.0;

            obligationPayloads.add(Map.of(
                    "obligation_id", ob.getId().toString(),
                    "category", ob.getCategory().name(),
                    "fulfilment_status", eval.riskRecord().getFulfilmentStatus(),
                    "risk_score", eval.riskRecord().getRiskScore(),
                    "risk_category", eval.riskRecord().getRiskCategory(),
                    "evidence_sufficiency", eval.riskRecord().getEvidenceSufficiency()
            ));
        }

        int totalOb = obligations.size();
        double overallScore = totalOb == 0 ? 0.0 : round2(scoreSum / totalOb);
        String overallCategory = classifyRiskCategory(overallScore);
        double completenessPct = totalOb == 0 ? 0.0 : round2(completenessSum / totalOb);

        assessment.setOverallRiskScore(overallScore);
        assessment.setRiskCategory(overallCategory);
        assessment.setObligationsAssessed(totalOb);
        assessment.setCriticalObligations(criticalCount);
        assessment.setHighRiskObligations(highCount);
        assessment.setOverdueObligations(overdueCount);
        assessment.setInsufficientEvidenceObligations(insufficientCount);
        assessment.setAssessmentCompletenessPct(completenessPct);
        assessment.setUnavailableDimensionsJson(new ArrayList<>(projectUnavailable));
        assessment.setStatus("CALCULATED");
        riskAssessmentRepository.save(assessment);

        generateAiRiskInterpretationWithFallback(project, assessment, obligationPayloads, changeMetric);

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "RISK_ASSESSMENT_CALCULATED", "EnvironmentalRiskAssessment", assessment.getId().toString(),
                Map.of("overall_risk_score", overallScore, "risk_category", overallCategory, "obligations", totalOb));

        return toDto(assessment);
    }

    private ObligationEvaluation evaluateObligation(
            Project project,
            EnvironmentalRiskAssessment assessment,
            RiskScoringConfiguration config,
            EnvironmentalObligation ob,
            List<MitigationAction> actions,
            List<EvidenceRecord> allEvidence,
            EnvironmentalChangeAssessment changeAssessment,
            EnvironmentalChangeMetric changeMetric,
            List<EnvironmentalChangeZone> changeZones
    ) {
        String normalizedType = normalizeCategory(ob.getCategory());
        List<ObligationEvidenceLink> links = new ArrayList<>();
        List<EnvironmentalRiskFactor> factors = new ArrayList<>();
        List<EnvironmentalRiskRecommendation> recs = new ArrayList<>();
        Map<String, Double> dimScores = new LinkedHashMap<>();
        List<String> unavailableDims = new ArrayList<>();

        // Filter relevant actions & obligation-scoped verified evidence
        List<MitigationAction> obActions = actions.stream()
                .filter(a -> ob.getId().equals(a.getObligationId()))
                .toList();
        Set<UUID> linkedEvidenceIds = new HashSet<>();
        fieldEvidenceLinkRepository.findByObligationId(ob.getId())
                .forEach(link -> linkedEvidenceIds.add(link.getEvidenceRecordId()));
        List<EvidenceRecord> verifiedEvidence = allEvidence.stream()
                .filter(e -> e.getVerificationStatus() == EvidenceVerificationStatus.VERIFIED)
                .filter(e -> ob.getId().equals(e.getObligationId()) || linkedEvidenceIds.contains(e.getId()))
                .toList();

        for (EvidenceRecord ev : verifiedEvidence) {
            links.add(ObligationEvidenceLink.builder()
                    .riskAssessmentId(assessment.getId())
                    .obligationId(ob.getId())
                    .projectId(project.getId())
                    .evidenceId(ev.getId().toString())
                    .evidenceType(ev.getEvidenceType() != null ? ev.getEvidenceType() : (ev.getClassification() != null ? ev.getClassification() : "EVIDENCE_RECORD"))
                    .sourceSystem("EVIDENCE_VAULT")
                    .observationDate(ev.getCreatedAt())
                    .spatialRelevance("PROJECT_BOUNDARY")
                    .temporalRelevance("CURRENT")
                    .verificationStatus(ev.getVerificationStatus().name())
                    .evidenceQuality("HIGH")
                    .relationshipRationale("Verified evidence record linked to project")
                    .build());
        }

        // Deterministic fulfilment calculation per obligation category
        Double targetQty = ob.getRequiredTarget() != null && ob.getRequiredTarget() > 0 ? ob.getRequiredTarget() : null;
        double verifiedQty = obActions.stream().mapToDouble(a -> a.getVerifiedQuantity() != null ? a.getVerifiedQuantity() : 0.0).sum();
        double survivingQty = obActions.stream().mapToDouble(a -> a.getSurvivingQuantity() != null ? a.getSurvivingQuantity() : 0.0).sum();

        Double fulfilmentPct = null;
        Double survivalRatePct = null;
        String fulfilmentStatus;
        String formula = "N/A";

        if (ob.getCategory() == ObligationCategory.COMPENSATORY_AFFORESTATION
                || ob.getCategory() == ObligationCategory.TREE_PLANTATION) {
            if (targetQty != null) {
                fulfilmentPct = round2(Math.min(100.0, (verifiedQty / targetQty) * 100.0));
                formula = "(verified_quantity / target_quantity) * 100";
                if (verifiedQty > 0) {
                    survivalRatePct = round2((survivingQty / verifiedQty) * 100.0);
                }
                if (fulfilmentPct >= 100.0) {
                    fulfilmentStatus = "FULFILLED";
                } else if (fulfilmentPct > 0.0) {
                    fulfilmentStatus = "PARTIALLY_FULFILLED";
                } else {
                    fulfilmentStatus = verifiedEvidence.isEmpty() ? "INSUFFICIENT_EVIDENCE" : "NOT_STARTED";
                }
                dimScores.put("FULFILMENT_GAP", round2(100.0 - fulfilmentPct));
                if (fulfilmentPct < 80.0) {
                    factors.add(EnvironmentalRiskFactor.builder()
                            .riskAssessmentId(assessment.getId())
                            .obligationId(ob.getId())
                            .factorCode("PLANTATION_FULFILMENT_GAP")
                            .severity(fulfilmentPct < 40.0 ? "HIGH" : "MODERATE")
                            .contributionScore(round2(100.0 - fulfilmentPct))
                            .description(String.format("Verified plantation %.0f vs required %.0f (%.1f%%)", verifiedQty, targetQty, fulfilmentPct))
                            .evidenceReferencesJson(List.of(ob.getId().toString()))
                            .build());
                    createAlertIfAbsent(project, assessment.getId(), ob.getId(), "PLANTATION_FULFILMENT_GAP",
                            fulfilmentPct < 40.0 ? "HIGH" : "MODERATE",
                            "Plantation fulfilment below 80% threshold.",
                            "Verify plantation records and schedule replanting if needed.");
                }
            } else {
                fulfilmentStatus = "NOT_ASSESSABLE";
                unavailableDims.add("FULFILMENT_GAP");
            }
        } else if (ob.getCategory() == ObligationCategory.TREE_SURVIVAL) {
            if (verifiedQty > 0) {
                survivalRatePct = round2((survivingQty / verifiedQty) * 100.0);
                fulfilmentPct = survivalRatePct;
                formula = "(surviving_quantity / verified_quantity) * 100";
                Double reqSurv = extractDoubleCriterion(ob.getComplianceCriteriaJson(), "required_survival_pct");
                if (reqSurv != null) {
                    fulfilmentStatus = survivalRatePct >= reqSurv ? "FULFILLED" : "AT_RISK";
                    dimScores.put("FULFILMENT_GAP", survivalRatePct >= reqSurv ? 0.0 : round2((reqSurv - survivalRatePct) * 2.0));
                } else {
                    fulfilmentStatus = "PENDING_VERIFICATION";
                    unavailableDims.add("FULFILMENT_GAP");
                }
            } else {
                fulfilmentStatus = "INSUFFICIENT_EVIDENCE";
                unavailableDims.add("FULFILMENT_GAP");
            }
        } else if (ob.getCategory() == ObligationCategory.VEGETATION_CONSERVATION
                || ob.getCategory() == ObligationCategory.LAND_RESTORATION) {
            if (changeAssessment != null && changeMetric != null && !"INSUFFICIENT_DATA".equals(changeAssessment.getEvidenceQuality())) {
                links.add(ObligationEvidenceLink.builder()
                        .riskAssessmentId(assessment.getId())
                        .obligationId(ob.getId())
                        .projectId(project.getId())
                        .evidenceId(changeAssessment.getId().toString())
                        .evidenceType("PHASE_5_CHANGE_ASSESSMENT")
                        .sourceSystem("ENVIRONMENTAL_CHANGE_ENGINE")
                        .observationDate(changeAssessment.getCompletedAt())
                        .spatialRelevance(hasSpatialOverlap(ob, changeZones) ? "OVERLAPS_OBLIGATION_ZONE" : "PROJECT_BOUNDARY")
                        .temporalRelevance("CURRENT")
                        .verificationStatus(changeAssessment.getReviewStatus())
                        .evidenceQuality(changeAssessment.getEvidenceQuality())
                        .relationshipRationale("Phase 5 satellite vegetation change assessment linked")
                        .build());

                double declinePct = changeMetric.getDeclinePct() != null ? changeMetric.getDeclinePct() : 0.0;
                if (declinePct > 10.0) {
                    fulfilmentStatus = "AT_RISK";
                    dimScores.put("FULFILMENT_GAP", Math.min(100.0, declinePct * 2.0));
                    recs.add(EnvironmentalRiskRecommendation.builder()
                            .riskAssessmentId(assessment.getId())
                            .obligationId(ob.getId())
                            .actionType("FIELD_INSPECTION")
                            .priority("HIGH")
                            .reason("Observed vegetation decline overlaps monitored area; field inspection required to establish cause.")
                            .build());
                    createAlertIfAbsent(project, assessment.getId(), ob.getId(), "PERSISTENT_VEGETATION_DECLINE",
                            declinePct >= 25.0 ? "HIGH" : "MODERATE",
                            String.format("Observed vegetation decline of %.1f%% in Phase 5 assessment.", declinePct),
                            "Dispatch field officer for ground verification (NDVI alone does not prove violation).");
                } else {
                    fulfilmentStatus = "FULFILLED";
                    dimScores.put("FULFILMENT_GAP", 5.0);
                }
            } else {
                fulfilmentStatus = "INSUFFICIENT_EVIDENCE";
                unavailableDims.add("FULFILMENT_GAP");
            }
        } else {
            if (!verifiedEvidence.isEmpty()) {
                fulfilmentStatus = "FULFILLED";
                fulfilmentPct = 100.0;
                dimScores.put("FULFILMENT_GAP", 0.0);
            } else {
                fulfilmentStatus = "INSUFFICIENT_EVIDENCE";
                unavailableDims.add("FULFILMENT_GAP");
            }
        }

        // Deadline & Schedule Risk
        Long remainingDays = null;
        Long overdueDays = null;
        if (ob.getDeadline() != null) {
            long days = Duration.between(OffsetDateTime.now(), ob.getDeadline()).toDays();
            if (days < 0) {
                overdueDays = Math.abs(days);
                remainingDays = 0L;
                fulfilmentStatus = "FULFILLED".equals(fulfilmentStatus) ? "FULFILLED" : "OVERDUE";
                dimScores.put("DEADLINE_RISK", Math.min(100.0, 60.0 + overdueDays));
                createAlertIfAbsent(project, assessment.getId(), ob.getId(), "OVERDUE_OBLIGATION", "CRITICAL",
                        String.format("Obligation is overdue by %d days.", overdueDays),
                        "Escalate to project proponent and verify compliance status.");
            } else {
                remainingDays = days;
                overdueDays = 0L;
                double dRisk = days <= 30 ? 70.0 : (days <= 90 ? 40.0 : 10.0);
                dimScores.put("DEADLINE_RISK", dRisk);
                if (days <= 30 && !"FULFILLED".equals(fulfilmentStatus)) {
                    createAlertIfAbsent(project, assessment.getId(), ob.getId(), "APPROACHING_DEADLINE", "HIGH",
                            String.format("Obligation deadline is in %d days.", days),
                            "Expedite verification evidence submission.");
                }
            }
        } else {
            unavailableDims.add("DEADLINE_RISK");
        }

        // Environmental Change Severity dimension
        if (changeAssessment != null && changeMetric != null && !"INSUFFICIENT_DATA".equals(changeAssessment.getEvidenceQuality())) {
            double declinePct = changeMetric.getDeclinePct() != null ? changeMetric.getDeclinePct() : 0.0;
            dimScores.put("ENVIRONMENTAL_CHANGE", Math.min(100.0, declinePct * 2.5));
        } else {
            unavailableDims.add("ENVIRONMENTAL_CHANGE");
        }

        // Evidence Quality dimension (low evidence quality NEVER produces low risk)
        String evidenceSufficiency;
        if (links.isEmpty()) {
            evidenceSufficiency = "INSUFFICIENT_EVIDENCE";
            dimScores.put("EVIDENCE_QUALITY", 75.0);
            createAlertIfAbsent(project, assessment.getId(), ob.getId(), "INSUFFICIENT_EVIDENCE", "MODERATE",
                    "No verified evidence or satellite assessment linked to obligation.",
                    "Upload and verify supporting evidence.");
            recs.add(EnvironmentalRiskRecommendation.builder()
                    .riskAssessmentId(assessment.getId())
                    .obligationId(ob.getId())
                    .actionType("REQUEST_EVIDENCE")
                    .priority("MEDIUM")
                    .reason("No verified field or satellite evidence linked to this obligation.")
                    .build());
        } else {
            evidenceSufficiency = "SUFFICIENT";
            dimScores.put("EVIDENCE_QUALITY", 10.0);
        }

        // Historical performance & unresolved alerts
        dimScores.put("HISTORICAL_PERFORMANCE", obActions.isEmpty() ? 30.0 : 10.0);
        long openAlerts = alertRepository.findByProjectIdOrderByDetectionDateDesc(project.getId())
                .stream().filter(a -> ob.getId().equals(a.getObligationId()) && !"RESOLVED".equals(a.getStatus()) && !"DISMISSED".equals(a.getStatus())).count();
        dimScores.put("UNRESOLVED_ALERTS", Math.min(100.0, openAlerts * 25.0));

        double riskScore = computeWeightedRiskScore(dimScores, config);
        String riskCategory = classifyRiskCategory(riskScore);

        ObligationRiskAssessment ora = ObligationRiskAssessment.builder()
                .riskAssessmentId(assessment.getId())
                .projectId(project.getId())
                .obligationId(ob.getId())
                .normalizedType(normalizedType)
                .fulfilmentStatus(fulfilmentStatus)
                .fulfilmentPct(fulfilmentPct)
                .survivalRatePct(survivalRatePct)
                .remainingDays(remainingDays)
                .overdueDays(overdueDays)
                .riskScore(riskScore)
                .riskCategory(riskCategory)
                .evidenceSufficiency(evidenceSufficiency)
                .dimensionScoresJson(dimScores)
                .unavailableDimensionsJson(unavailableDims)
                .explanation(String.format("Type=%s, Status=%s, Risk=%.1f (%s), Evidence=%s",
                        normalizedType, fulfilmentStatus, riskScore, riskCategory, evidenceSufficiency))
                .build();

        ObligationFulfilmentMetric fm = ObligationFulfilmentMetric.builder()
                .riskAssessmentId(assessment.getId())
                .obligationId(ob.getId())
                .targetQuantity(targetQty)
                .targetUnit(ob.getTargetUnit())
                .verifiedQuantity(verifiedQty)
                .survivingQuantity(survivingQty)
                .requiredSurvivalPct(extractDoubleCriterion(ob.getComplianceCriteriaJson(), "required_survival_pct"))
                .measuredSurvivalPct(survivalRatePct)
                .fulfilmentPct(fulfilmentPct)
                .calculationFormula(formula)
                .build();

        return new ObligationEvaluation(ora, fm, links, factors, recs);
    }

    public static double computeWeightedRiskScore(Map<String, Double> dimScores, RiskScoringConfiguration cfg) {
        Map<String, Double> weights = Map.of(
                "FULFILMENT_GAP", cfg.getFulfilmentGapWeight(),
                "DEADLINE_RISK", cfg.getDeadlineRiskWeight(),
                "ENVIRONMENTAL_CHANGE", cfg.getEnvironmentalChangeWeight(),
                "EVIDENCE_QUALITY", cfg.getEvidenceQualityWeight(),
                "HISTORICAL_PERFORMANCE", cfg.getHistoricalPerformanceWeight(),
                "UNRESOLVED_ALERTS", cfg.getUnresolvedAlertsWeight()
        );
        double weightedSum = 0.0;
        double activeWeightSum = 0.0;
        for (Map.Entry<String, Double> e : dimScores.entrySet()) {
            double w = weights.getOrDefault(e.getKey(), 0.0);
            weightedSum += e.getValue() * w;
            activeWeightSum += w;
        }
        if (activeWeightSum <= 0.0) return 50.0;
        return round2(Math.min(100.0, Math.max(0.0, weightedSum / activeWeightSum)));
    }

    public static String classifyRiskCategory(double score) {
        if (score >= 75.0) return "CRITICAL";
        if (score >= 50.0) return "HIGH";
        if (score >= 25.0) return "MODERATE";
        return "LOW";
    }

    private boolean hasSpatialOverlap(EnvironmentalObligation ob, List<EnvironmentalChangeZone> zones) {
        if (zones.isEmpty()) return false;
        if (ob.getApplicableArea() == null) return true; // Applies to full project area
        return zones.stream().anyMatch(z -> z.getGeometry() != null && ob.getApplicableArea().intersects(z.getGeometry()));
    }

    private void createAlertIfAbsent(
            Project project, UUID riskAssessmentId, UUID obligationId,
            String category, String severity, String description, String recommendedAction
    ) {
        String dedupKey = project.getId() + ":" + obligationId + ":" + category;
        Optional<EnvironmentalRiskAlert> existing = alertRepository.findFirstByProjectIdAndDedupKeyAndStatusIn(
                project.getId(), dedupKey, List.of("OPEN", "ACKNOWLEDGED", "UNDER_REVIEW", "ACTION_REQUIRED"));
        if (existing.isEmpty()) {
            alertRepository.save(EnvironmentalRiskAlert.builder()
                    .projectId(project.getId())
                    .organizationId(project.getOrganizationId())
                    .riskAssessmentId(riskAssessmentId)
                    .obligationId(obligationId)
                    .alertCategory(category)
                    .severity(severity)
                    .description(description)
                    .evidenceReferencesJson(List.of(obligationId.toString()))
                    .recommendedAction(recommendedAction)
                    .status("OPEN")
                    .dedupKey(dedupKey)
                    .build());
        }
    }

    @SuppressWarnings("unchecked")
    private void generateAiRiskInterpretationWithFallback(
            Project project,
            EnvironmentalRiskAssessment assessment,
            List<Map<String, Object>> obligationPayloads,
            EnvironmentalChangeMetric changeMetric
    ) {
        long t0 = System.currentTimeMillis();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("project_id", project.getId().toString());
        payload.put("project_name", project.getName());
        payload.put("overall_risk_score", assessment.getOverallRiskScore());
        payload.put("risk_category", assessment.getRiskCategory());
        payload.put("obligations", obligationPayloads);
        if (changeMetric != null) {
            payload.put("phase5_ndvi_delta_mean", changeMetric.getNdviDeltaMean());
            payload.put("phase5_decline_pct", changeMetric.getDeclinePct());
        }

        try {
            Map<String, Object> aiResp = qwenIntelligenceClient.interpretRisk(payload);
            long elapsed = System.currentTimeMillis() - t0;
            aiInterpretationRepository.save(EnvironmentalRiskAiInterpretation.builder()
                    .riskAssessmentId(assessment.getId())
                    .projectId(project.getId())
                    .modelId("Qwen/Qwen3-VL-2B-Instruct")
                    .promptVersion("phase6-v1")
                    .aiStatus("QWEN_VERIFIED")
                    .riskSummary(String.valueOf(aiResp.getOrDefault("riskSummary", "")))
                    .structuredOutputJson(aiResp)
                    .evidenceGapsJson((List<String>) aiResp.getOrDefault("evidenceGaps", List.of()))
                    .generationMs(elapsed)
                    .build());
        } catch (Exception ex) {
            long elapsed = System.currentTimeMillis() - t0;
            String summary = String.format(
                    "Project %s has an overall deterministic risk score of %.1f (%s) across %d assessed obligations (%d critical, %d high, %d insufficient evidence). Human review is required.",
                    project.getName(), assessment.getOverallRiskScore(), assessment.getRiskCategory(),
                    assessment.getObligationsAssessed(), assessment.getCriticalObligations(),
                    assessment.getHighRiskObligations(), assessment.getInsufficientEvidenceObligations());
            List<String> gaps = assessment.getInsufficientEvidenceObligations() > 0
                    ? List.of("One or more obligations lack verified field or satellite evidence.")
                    : List.of("Routine authority verification recommended.");

            aiInterpretationRepository.save(EnvironmentalRiskAiInterpretation.builder()
                    .riskAssessmentId(assessment.getId())
                    .projectId(project.getId())
                    .modelId("Qwen/Qwen3-VL-2B-Instruct")
                    .promptVersion("phase6-v1")
                    .aiStatus("FALLBACK_DETERMINISTIC")
                    .riskSummary(summary)
                    .structuredOutputJson(Map.of(
                            "riskSummary", summary,
                            "riskCategory", assessment.getRiskCategory(),
                            "requiresHumanReview", true
                    ))
                    .evidenceGapsJson(gaps)
                    .generationMs(elapsed)
                    .build());
        }
    }

    private RiskScoringConfiguration resolveScoringConfig(String versionLabel) {
        if (versionLabel != null && !versionLabel.isBlank()) {
            return scoringConfigRepository.findByVersionLabel(versionLabel)
                    .orElseThrow(() -> new ResourceNotFoundException("Scoring config not found: " + versionLabel));
        }
        return scoringConfigRepository.findFirstByIsActiveTrueOrderByCreatedAtDesc()
                .orElseGet(() -> scoringConfigRepository.save(RiskScoringConfiguration.builder()
                        .versionLabel("v1.0-default")
                        .isActive(true)
                        .build()));
    }

    @Transactional(readOnly = true)
    public List<RiskAssessmentSummaryDto> listAssessments(UUID projectId) {
        projectService.getProjectEntityAuthorized(projectId);
        return riskAssessmentRepository.findByProjectIdOrderByCreatedAtDesc(projectId).stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public RiskAssessmentSummaryDto getAssessment(UUID projectId, UUID assessmentId) {
        projectService.getProjectEntityAuthorized(projectId);
        return toDto(getAssessmentAuthorized(projectId, assessmentId));
    }

    @Transactional(readOnly = true)
    public List<ObligationRiskDetailDto> getObligationRisks(UUID projectId, UUID assessmentId) {
        projectService.getProjectEntityAuthorized(projectId);
        getAssessmentAuthorized(projectId, assessmentId);
        Map<UUID, EnvironmentalObligation> obMap = new HashMap<>();
        obligationRepository.findByProjectIdOrderByCreatedAtDesc(projectId).forEach(o -> obMap.put(o.getId(), o));
        Map<UUID, ObligationFulfilmentMetric> fmMap = new HashMap<>();
        fulfilmentMetricRepository.findByRiskAssessmentId(assessmentId).forEach(f -> fmMap.put(f.getObligationId(), f));

        return obligationRiskRepository.findByRiskAssessmentIdOrderByRiskScoreDesc(assessmentId).stream()
                .map(r -> {
                    EnvironmentalObligation ob = obMap.get(r.getObligationId());
                    ObligationFulfilmentMetric fm = fmMap.get(r.getObligationId());
                    return new ObligationRiskDetailDto(
                            r.getId(), r.getObligationId(),
                            ob != null ? ob.getDescription() : "",
                            ob != null ? ob.getCategory().name() : "",
                            r.getNormalizedType(), r.getFulfilmentStatus(),
                            fm != null ? fm.getTargetQuantity() : null,
                            fm != null ? fm.getTargetUnit() : null,
                            fm != null ? fm.getVerifiedQuantity() : null,
                            r.getFulfilmentPct(), r.getSurvivalRatePct(),
                            ob != null ? ob.getDeadline() : null,
                            r.getRemainingDays(), r.getOverdueDays(),
                            r.getRiskScore(), r.getRiskCategory(), r.getEvidenceSufficiency(),
                            r.getDimensionScoresJson(), r.getUnavailableDimensionsJson(),
                            r.getExplanation()
                    );
                }).toList();
    }

    @Transactional(readOnly = true)
    public List<EnvironmentalRiskFactor> getRiskFactors(UUID projectId, UUID assessmentId) {
        projectService.getProjectEntityAuthorized(projectId);
        getAssessmentAuthorized(projectId, assessmentId);
        return riskFactorRepository.findByRiskAssessmentIdOrderByContributionScoreDesc(assessmentId);
    }

    @Transactional(readOnly = true)
    public List<EnvironmentalRiskRecommendation> getRecommendations(UUID projectId, UUID assessmentId) {
        projectService.getProjectEntityAuthorized(projectId);
        getAssessmentAuthorized(projectId, assessmentId);
        return recommendationRepository.findByRiskAssessmentId(assessmentId);
    }

    @Transactional(readOnly = true)
    public List<ObligationEvidenceLink> getEvidenceLinks(UUID projectId, UUID assessmentId) {
        projectService.getProjectEntityAuthorized(projectId);
        getAssessmentAuthorized(projectId, assessmentId);
        return evidenceLinkRepository.findByRiskAssessmentId(assessmentId);
    }

    @Transactional(readOnly = true)
    public EnvironmentalRiskAiInterpretation getAiInterpretation(UUID projectId, UUID assessmentId) {
        projectService.getProjectEntityAuthorized(projectId);
        getAssessmentAuthorized(projectId, assessmentId);
        return aiInterpretationRepository.findFirstByRiskAssessmentIdOrderByCreatedAtDesc(assessmentId)
                .orElseThrow(() -> new ResourceNotFoundException("AI risk interpretation not found"));
    }

    @Transactional(readOnly = true)
    public List<EnvironmentalRiskAlert> getAlerts(UUID projectId) {
        projectService.getProjectEntityAuthorized(projectId);
        return alertRepository.findByProjectIdOrderByDetectionDateDesc(projectId);
    }

    @Transactional
    public EnvironmentalRiskAlert updateAlert(UUID projectId, UUID alertId, UpdateAlertStatusRequest req) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        EnvironmentalRiskAlert alert = alertRepository.findById(alertId)
                .filter(a -> a.getProjectId().equals(projectId))
                .orElseThrow(() -> new ResourceNotFoundException("Risk alert not found"));
        if (req.status() != null && !req.status().isBlank()) {
            alert.setStatus(req.status());
        }
        if (req.resolutionNotes() != null) {
            alert.setResolutionNotes(req.resolutionNotes());
        }
        if (req.assignedReviewer() != null) {
            alert.setAssignedReviewer(req.assignedReviewer());
        }
        EnvironmentalRiskAlert saved = alertRepository.save(alert);
        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "RISK_ALERT_UPDATED", "EnvironmentalRiskAlert", alertId.toString(),
                Map.of("status", saved.getStatus()));
        return saved;
    }

    @Transactional
    public RiskAssessmentSummaryDto submit(UUID projectId, UUID assessmentId, RiskReviewDecisionRequest req) {
        return transitionReview(projectId, assessmentId, "SUBMIT", "SUBMITTED_FOR_REVIEW", req);
    }

    @Transactional
    public RiskAssessmentSummaryDto approve(UUID projectId, UUID assessmentId, RiskReviewDecisionRequest req) {
        return transitionReview(projectId, assessmentId, "APPROVE", "APPROVED", req);
    }

    @Transactional
    public RiskAssessmentSummaryDto reject(UUID projectId, UUID assessmentId, RiskReviewDecisionRequest req) {
        return transitionReview(projectId, assessmentId, "REJECT", "REJECTED", req);
    }

    @Transactional(readOnly = true)
    public List<EnvironmentalRiskReviewHistory> getHistory(UUID projectId, UUID assessmentId) {
        projectService.getProjectEntityAuthorized(projectId);
        getAssessmentAuthorized(projectId, assessmentId);
        return reviewHistoryRepository.findByRiskAssessmentIdOrderByCreatedAtDesc(assessmentId);
    }

    private RiskAssessmentSummaryDto transitionReview(
            UUID projectId, UUID assessmentId, String action, String newStatus, RiskReviewDecisionRequest req) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        EnvironmentalRiskAssessment assessment = getAssessmentAuthorized(projectId, assessmentId);
        String prev = assessment.getReviewStatus();
        assessment.setReviewStatus(newStatus);
        assessment.setReviewedBy(tenantContext.currentUserId());
        assessment.setReviewedAt(OffsetDateTime.now());
        riskAssessmentRepository.save(assessment);

        reviewHistoryRepository.save(EnvironmentalRiskReviewHistory.builder()
                .riskAssessmentId(assessmentId)
                .projectId(projectId)
                .organizationId(project.getOrganizationId())
                .action(action)
                .previousStatus(prev)
                .newStatus(newStatus)
                .reviewerId(tenantContext.currentUserId())
                .comments(req != null ? req.comments() : null)
                .build());

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "RISK_ASSESSMENT_" + action, "EnvironmentalRiskAssessment", assessmentId.toString(),
                Map.of("previous_status", prev, "new_status", newStatus));
        return toDto(assessment);
    }

    private EnvironmentalRiskAssessment getAssessmentAuthorized(UUID projectId, UUID assessmentId) {
        return riskAssessmentRepository.findById(assessmentId)
                .filter(a -> a.getProjectId().equals(projectId))
                .orElseThrow(() -> new ResourceNotFoundException("Risk assessment not found"));
    }

    private static String normalizeCategory(ObligationCategory cat) {
        return switch (cat) {
            case COMPENSATORY_AFFORESTATION, TREE_PLANTATION -> "COMPENSATORY_PLANTATION";
            case TREE_SURVIVAL -> "TREE_SURVIVAL";
            case VEGETATION_CONSERVATION -> "VEGETATION_PROTECTION";
            case WATER_CONSERVATION -> "WATER_CONSERVATION";
            case LAND_RESTORATION -> "LAND_RESTORATION";
            default -> "REGULATORY_CONDITION";
        };
    }

    private static Double extractDoubleCriterion(Map<String, Object> criteria, String key) {
        if (criteria == null || !criteria.containsKey(key)) return null;
        Object val = criteria.get(key);
        return val instanceof Number n ? n.doubleValue() : null;
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private RiskAssessmentSummaryDto toDto(EnvironmentalRiskAssessment a) {
        return new RiskAssessmentSummaryDto(
                a.getId(), a.getProjectId(), a.getScoringConfigId(), a.getChangeAssessmentId(),
                a.getOverallRiskScore(), a.getRiskCategory(), a.getObligationsAssessed(),
                a.getCriticalObligations(), a.getHighRiskObligations(),
                a.getOverdueObligations(), a.getInsufficientEvidenceObligations(),
                a.getAssessmentCompletenessPct(), a.getUnavailableDimensionsJson(),
                a.getStatus(), a.getReviewStatus(), a.getReviewedAt(), a.getCreatedAt()
        );
    }

    private record ObligationEvaluation(
            ObligationRiskAssessment riskRecord,
            ObligationFulfilmentMetric fulfilmentMetric,
            List<ObligationEvidenceLink> evidenceLinks,
            List<EnvironmentalRiskFactor> riskFactors,
            List<EnvironmentalRiskRecommendation> recommendations
    ) {}
}
