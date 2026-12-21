package com.ritam.compliance.service;

import com.ritam.audit.entity.AuditLog;
import com.ritam.audit.repository.AuditLogRepository;
import com.ritam.audit.service.AuditService;
import com.ritam.compliance.dto.ComplianceDtos.*;
import com.ritam.evidence.entity.EvidenceRecord;
import com.ritam.evidence.entity.EvidenceVerificationStatus;
import com.ritam.evidence.repository.EvidenceRecordRepository;
import com.ritam.mitigation.entity.MitigationAction;
import com.ritam.mitigation.repository.MitigationActionRepository;
import com.ritam.obligation.entity.EnvironmentalObligation;
import com.ritam.obligation.entity.ObligationCategory;
import com.ritam.obligation.entity.ObligationStatus;
import com.ritam.obligation.repository.EnvironmentalObligationRepository;
import com.ritam.project.entity.Project;
import com.ritam.project.service.ProjectService;
import com.ritam.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ComplianceService {

    private final ProjectService projectService;
    private final EnvironmentalObligationRepository obligationRepository;
    private final MitigationActionRepository mitigationActionRepository;
    private final EvidenceRecordRepository evidenceRecordRepository;
    private final AuditLogRepository auditLogRepository;
    private final TenantContext tenantContext;
    private final AuditService auditService;

    @Transactional
    public ProjectComplianceResponse evaluateProjectCompliance(UUID projectId) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        List<EnvironmentalObligation> obligations = obligationRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        List<MitigationAction> actions = mitigationActionRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        List<EvidenceRecord> verifiedEvidence = evidenceRecordRepository.findByProjectIdAndVerificationStatus(
                projectId, EvidenceVerificationStatus.VERIFIED);

        List<ObligationComplianceDetail> details = evaluateObligationDetails(obligations, actions, verifiedEvidence);

        int totalObligations = details.size();
        int verifiedObligations = (int) obligations.stream().filter(o -> o.getStatus() == ObligationStatus.VERIFIED).count();
        int overdueObligations = (int) details.stream().filter(ObligationComplianceDetail::overdue).count();
        int pendingObligations = totalObligations - verifiedObligations;
        int coveredObligations = (int) details.stream().filter(ObligationComplianceDetail::coveredForKpi).count();

        double coveragePct = totalObligations == 0
                ? 0.0
                : Math.round((coveredObligations * 100.0 / totalObligations) * 100.0) / 100.0;

        int targetTrees = actions.stream().mapToInt(a -> a.getTargetQuantity() != null ? a.getTargetQuantity() : 0).sum();
        int verifiedTrees = actions.stream().mapToInt(a -> a.getVerifiedQuantity() != null ? a.getVerifiedQuantity() : 0).sum();
        int survivingTrees = actions.stream().mapToInt(a -> a.getSurvivingQuantity() != null ? a.getSurvivingQuantity() : 0).sum();

        double verificationRate = calculateVerificationRate(verifiedTrees, targetTrees);
        double survivalRate = calculateSurvivalRate(survivingTrees, verifiedTrees);
        String overallStatus = assessOverallStatus(totalObligations, coveredObligations, overdueObligations, targetTrees, verifiedTrees, survivalRate);

        Map<String, Integer> statusBreakdown = new LinkedHashMap<>();
        for (ObligationStatus st : ObligationStatus.values()) {
            statusBreakdown.put(st.name(), 0);
        }
        for (EnvironmentalObligation o : obligations) {
            statusBreakdown.merge(o.getStatus().name(), 1, Integer::sum);
        }

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "COMPLIANCE_EVALUATED", "Project", projectId.toString(),
                Map.of("compliance_status", overallStatus, "verified_obligation_coverage_pct", coveragePct));

        return new ProjectComplianceResponse(
                projectId, overallStatus, totalObligations, verifiedObligations, pendingObligations,
                overdueObligations, coveredObligations, coveragePct,
                targetTrees, verifiedTrees, survivingTrees, verificationRate, survivalRate,
                statusBreakdown, OffsetDateTime.now()
        );
    }

    @Transactional(readOnly = true)
    public List<ObligationComplianceDetail> evaluateProjectObligations(UUID projectId) {
        projectService.getProjectEntityAuthorized(projectId);
        List<EnvironmentalObligation> obligations = obligationRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        List<MitigationAction> actions = mitigationActionRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        List<EvidenceRecord> verifiedEvidence = evidenceRecordRepository.findByProjectIdAndVerificationStatus(
                projectId, EvidenceVerificationStatus.VERIFIED);
        return evaluateObligationDetails(obligations, actions, verifiedEvidence);
    }

    @Transactional(readOnly = true)
    public List<AuditLog> getComplianceHistory(UUID projectId) {
        projectService.getProjectEntityAuthorized(projectId);
        return auditLogRepository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc("Project", projectId.toString());
    }

    public static double calculateSurvivalRate(int survivingPlants, int verifiedPlants) {
        if (verifiedPlants <= 0) return 0.0;
        return Math.round(((survivingPlants * 100.0) / verifiedPlants) * 100.0) / 100.0;
    }

    public static double calculateVerificationRate(int verifiedPlants, int targetPlants) {
        if (targetPlants <= 0) return 0.0;
        return Math.round(((verifiedPlants * 100.0) / targetPlants) * 100.0) / 100.0;
    }

    public static String assessMoefccTreeStatus(int targetTrees, int verifiedTrees, double survivalRate) {
        if (targetTrees == 0) return "BASELINE_ONLY";
        if (verifiedTrees < targetTrees * 0.8) return "NEEDS_ATTENTION";
        if (survivalRate < 70.0) return "AT_RISK";
        return "COMPLIANT";
    }

    private String assessOverallStatus(int totalObligations, int coveredObligations, int overdueObligations,
                                       int targetTrees, int verifiedTrees, double survivalRate) {
        if (totalObligations == 0 && targetTrees == 0) return "BASELINE_ONLY";
        if (overdueObligations > 0) return "NON_COMPLIANT";
        if (targetTrees > 0) {
            String treeStatus = assessMoefccTreeStatus(targetTrees, verifiedTrees, survivalRate);
            if (!"COMPLIANT".equals(treeStatus)) return treeStatus;
        }
        if (totalObligations > 0 && coveredObligations < totalObligations) return "IN_PROGRESS";
        return "COMPLIANT";
    }

    private List<ObligationComplianceDetail> evaluateObligationDetails(
            List<EnvironmentalObligation> obligations,
            List<MitigationAction> actions,
            List<EvidenceRecord> verifiedEvidence) {

        OffsetDateTime now = OffsetDateTime.now();
        List<ObligationComplianceDetail> details = new ArrayList<>();

        for (EnvironmentalObligation o : obligations) {
            int freqDays = o.getVerificationFrequencyDays() != null ? o.getVerificationFrequencyDays() : 90;
            OffsetDateTime freshnessCutoff = now.minusDays(freqDays);

            List<EvidenceRecord> obEvidence = verifiedEvidence.stream()
                    .filter(e -> o.getId().equals(e.getObligationId()))
                    .toList();

            boolean hasCurrent = obEvidence.stream().anyMatch(e -> e.getVerifiedAt() != null && e.getVerifiedAt().isAfter(freshnessCutoff));
            boolean hasSpatial = o.getApplicableArea() != null || obEvidence.stream().anyMatch(e -> e.getLocation() != null);
            boolean hasFieldVerified = !obEvidence.isEmpty() || o.getStatus() == ObligationStatus.VERIFIED;

            boolean categoryThresholdMet = evaluateCategorySpecificRules(o, actions);
            boolean coveredForKpi = hasCurrent && hasSpatial && hasFieldVerified && categoryThresholdMet;
            boolean overdue = o.getDeadline() != null && o.getDeadline().isBefore(now) && o.getStatus() != ObligationStatus.VERIFIED;

            String reason = coveredForKpi
                    ? "Meets currency, spatial, field verification, and category-specific criteria"
                    : "Missing: " + String.join(", ", buildMissingReasons(hasCurrent, hasSpatial, hasFieldVerified, categoryThresholdMet));

            details.add(new ObligationComplianceDetail(
                    o.getId(), o.getCategory(), o.getDescription(), o.getStatus(),
                    hasCurrent, hasSpatial, hasFieldVerified, coveredForKpi,
                    obEvidence.size(), o.getDeadline(), overdue, o.getComplianceCriteriaJson(), reason
            ));
        }
        return details;
    }

    private boolean evaluateCategorySpecificRules(EnvironmentalObligation o, List<MitigationAction> actions) {
        if (o.getCategory() == ObligationCategory.TREE_PLANTATION
                || o.getCategory() == ObligationCategory.COMPENSATORY_AFFORESTATION
                || o.getCategory() == ObligationCategory.TREE_SURVIVAL) {
            List<MitigationAction> linked = actions.stream()
                    .filter(a -> o.getId().equals(a.getObligationId()))
                    .toList();
            if (linked.isEmpty()) return true;
            int target = linked.stream().mapToInt(a -> a.getTargetQuantity() != null ? a.getTargetQuantity() : 0).sum();
            int verified = linked.stream().mapToInt(a -> a.getVerifiedQuantity() != null ? a.getVerifiedQuantity() : 0).sum();
            int surviving = linked.stream().mapToInt(a -> a.getSurvivingQuantity() != null ? a.getSurvivingQuantity() : 0).sum();
            double survival = calculateSurvivalRate(surviving, verified);
            return "COMPLIANT".equals(assessMoefccTreeStatus(target, verified, survival));
        }
        return true;
    }

    private List<String> buildMissingReasons(boolean current, boolean spatial, boolean field, boolean criteria) {
        List<String> list = new ArrayList<>();
        if (!current) list.add("current verified evidence within frequency window");
        if (!spatial) list.add("spatial geometry");
        if (!field) list.add("field-verified evidence");
        if (!criteria) list.add("category compliance thresholds");
        return list;
    }
}
