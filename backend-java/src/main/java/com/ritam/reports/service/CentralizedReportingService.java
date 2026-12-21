package com.ritam.reports.service;

import com.ritam.audit.service.AuditService;
import com.ritam.baseline.entity.SpatialBaseline;
import com.ritam.baseline.entity.SpatialBaselineVersion;
import com.ritam.baseline.repository.SpatialBaselineRepository;
import com.ritam.baseline.repository.SpatialBaselineVersionRepository;
import com.ritam.change.entity.EnvironmentalChangeAssessment;
import com.ritam.change.entity.EnvironmentalChangeMetric;
import com.ritam.change.repository.EnvironmentalChangeAssessmentRepository;
import com.ritam.change.repository.EnvironmentalChangeMetricRepository;
import com.ritam.common.exception.BadRequestException;
import com.ritam.common.exception.ResourceNotFoundException;
import com.ritam.common.util.Sha256Util;
import com.ritam.compliance.entity.ComplianceAssessment;
import com.ritam.compliance.entity.ComplianceObligationResult;
import com.ritam.compliance.entity.CorrectiveAction;
import com.ritam.compliance.repository.ComplianceAssessmentRepository;
import com.ritam.compliance.repository.ComplianceObligationResultRepository;
import com.ritam.compliance.repository.CorrectiveActionRepository;
import com.ritam.document.entity.ProjectDocument;
import com.ritam.document.repository.ProjectDocumentRepository;
import com.ritam.evidence.entity.EvidenceRecord;
import com.ritam.evidence.repository.EvidenceRecordRepository;
import com.ritam.field.entity.FieldInspection;
import com.ritam.field.repository.FieldInspectionRepository;
import com.ritam.geospatial.entity.ProjectGeometry;
import com.ritam.geospatial.repository.ProjectGeometryRepository;
import com.ritam.obligation.entity.EnvironmentalObligation;
import com.ritam.obligation.repository.EnvironmentalObligationRepository;
import com.ritam.project.entity.Project;
import com.ritam.project.service.ProjectService;
import com.ritam.reports.entity.EnvironmentalReport;
import com.ritam.reports.entity.ReportGenerationHistory;
import com.ritam.reports.entity.ReportTemplate;
import com.ritam.reports.repository.EnvironmentalReportRepository;
import com.ritam.reports.repository.ReportGenerationHistoryRepository;
import com.ritam.reports.repository.ReportTemplateRepository;
import com.ritam.risk.entity.EnvironmentalRiskAlert;
import com.ritam.risk.entity.EnvironmentalRiskAssessment;
import com.ritam.risk.repository.EnvironmentalRiskAlertRepository;
import com.ritam.risk.repository.EnvironmentalRiskAssessmentRepository;
import com.ritam.satellite.entity.SatelliteObservation;
import com.ritam.satellite.repository.SatelliteObservationRepository;
import com.ritam.security.TenantContext;
import com.ritam.storage.ObjectStorageService;
import com.ritam.treeverification.entity.TreeChangeAnomaly;
import com.ritam.treeverification.entity.TreeDetectionRun;
import com.ritam.treeverification.entity.TreeVerificationDataset;
import com.ritam.treeverification.repository.TreeChangeAnomalyRepository;
import com.ritam.treeverification.repository.TreeDetectionRunRepository;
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
public class CentralizedReportingService {

    private final ProjectService projectService;
    private final ProjectDocumentRepository documentRepository;
    private final EnvironmentalObligationRepository obligationRepository;
    private final ProjectGeometryRepository geometryRepository;
    private final SpatialBaselineRepository baselineRepository;
    private final SpatialBaselineVersionRepository baselineVersionRepository;
    private final SatelliteObservationRepository satelliteObservationRepository;
    private final EnvironmentalChangeAssessmentRepository changeAssessmentRepository;
    private final EnvironmentalChangeMetricRepository changeMetricRepository;
    private final EnvironmentalRiskAssessmentRepository riskAssessmentRepository;
    private final EnvironmentalRiskAlertRepository riskAlertRepository;
    private final FieldInspectionRepository inspectionRepository;
    private final EvidenceRecordRepository evidenceRecordRepository;
    private final ComplianceAssessmentRepository complianceAssessmentRepository;
    private final ComplianceObligationResultRepository complianceResultRepository;
    private final CorrectiveActionRepository correctiveActionRepository;
    private final ReportTemplateRepository templateRepository;
    private final EnvironmentalReportRepository reportRepository;
    private final ReportGenerationHistoryRepository historyRepository;
    private final ObjectStorageService objectStorageService;
    private final TreeVerificationDatasetRepository treeDatasetRepository;
    private final TreeDetectionRunRepository treeDetectionRunRepository;
    private final TreeChangeAnomalyRepository treeChangeAnomalyRepository;
    private final TenantContext tenantContext;
    private final AuditService auditService;

    @Transactional
    public EnvironmentalReport generateReport(
            UUID projectId,
            String reportType,
            String title,
            UUID templateId,
            UUID previousVersionId
    ) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        String rType = (reportType != null && !reportType.isBlank())
                ? reportType.toUpperCase()
                : "COMPLETE_PROJECT_REPORT";

        ReportTemplate template = templateId != null
                ? templateRepository.findById(templateId)
                .filter(t -> t.getOrganizationId().equals(project.getOrganizationId()) || tenantContext.isElevatedAuthority())
                .orElseThrow(() -> new ResourceNotFoundException("Report template not found"))
                : null;

        int nextVersion = 1;
        if (previousVersionId != null) {
            EnvironmentalReport prev = getReportAuthorized(previousVersionId);
            nextVersion = prev.getVersionNumber() + 1;
        }

        // Gather authoritative source records across Phases 1-8
        List<ProjectDocument> docs = documentRepository.findByProjectIdOrderByUploadedAtDesc(projectId);
        List<EnvironmentalObligation> obligations = obligationRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        Optional<ProjectGeometry> approvedGeo = geometryRepository.findByProjectIdOrderByCreatedAtDesc(projectId)
                .stream().filter(g -> "APPROVED".equalsIgnoreCase(g.getStatus())).findFirst();
        List<SpatialBaseline> baselines = baselineRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        Optional<SpatialBaseline> approvedBaseline = baselines.stream().filter(b -> "APPROVED".equalsIgnoreCase(b.getStatus())).findFirst();
        SpatialBaselineVersion baselineVer = approvedBaseline.map(SpatialBaseline::getCurrentVersionId)
                .flatMap(baselineVersionRepository::findById).orElse(null);
        List<SatelliteObservation> satObs = satelliteObservationRepository.findByProjectIdOrderByAcquisitionDateDesc(projectId);
        List<EnvironmentalChangeAssessment> changes = changeAssessmentRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        EnvironmentalChangeMetric latestMetric = changes.isEmpty() ? null
                : changeMetricRepository.findByAssessmentId(changes.get(0).getId()).orElse(null);
        List<EnvironmentalRiskAssessment> risks = riskAssessmentRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        List<EnvironmentalRiskAlert> alerts = riskAlertRepository.findByProjectIdOrderByDetectionDateDesc(projectId);
        List<FieldInspection> inspections = inspectionRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        List<EvidenceRecord> evidence = evidenceRecordRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        List<ComplianceAssessment> complianceList = complianceAssessmentRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        ComplianceAssessment latestCompliance = complianceList.isEmpty() ? null : complianceList.get(0);
        List<ComplianceObligationResult> complianceResults = latestCompliance == null ? List.of()
                : complianceResultRepository.findByComplianceAssessmentId(latestCompliance.getId());
        List<CorrectiveAction> correctiveActions = correctiveActionRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        List<TreeVerificationDataset> treeDatasets = treeDatasetRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        List<TreeDetectionRun> treeRuns = treeDetectionRunRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        List<TreeChangeAnomaly> treeAnomalies = treeChangeAnomalyRepository.findByProjectIdOrderByCreatedAtDesc(projectId);

        Map<String, Object> sources = new LinkedHashMap<>();
        sources.put("project_id", projectId.toString());
        sources.put("documents_count", docs.size());
        sources.put("obligations_count", obligations.size());
        sources.put("approved_geometry_id", approvedGeo.map(g -> g.getId().toString()).orElse(null));
        sources.put("approved_baseline_id", approvedBaseline.map(b -> b.getId().toString()).orElse(null));
        sources.put("satellite_observations_count", satObs.size());
        sources.put("latest_change_assessment_id", changes.isEmpty() ? null : changes.get(0).getId().toString());
        sources.put("latest_risk_assessment_id", risks.isEmpty() ? null : risks.get(0).getId().toString());
        sources.put("field_inspections_count", inspections.size());
        sources.put("evidence_records_count", evidence.size());
        sources.put("latest_compliance_assessment_id", latestCompliance == null ? null : latestCompliance.getId().toString());
        sources.put("detectree2_datasets_count", treeDatasets.size());
        sources.put("detectree2_runs_count", treeRuns.size());
        sources.put("detectree2_anomalies_count", treeAnomalies.size());

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("project_name", project.getName());
        payload.put("project_status", project.getStatus().name());
        payload.put("area_hectares", project.getAreaHectares());
        payload.put("report_type", rType);
        payload.put("template_branding", template != null ? template.getDepartmentBranding() : "RITAM Environmental Intelligence Authority");
        payload.put("obligations_total", obligations.size());
        payload.put("baseline_ndvi_mean", baselineVer != null ? baselineVer.getNdviMean() : null);
        payload.put("latest_ndvi_delta_mean", latestMetric != null ? latestMetric.getNdviDeltaMean() : null);
        payload.put("latest_decline_pct", latestMetric != null ? latestMetric.getDeclinePct() : null);
        payload.put("latest_risk_score", risks.isEmpty() ? null : risks.get(0).getOverallRiskScore());
        payload.put("latest_risk_category", risks.isEmpty() ? null : risks.get(0).getRiskCategory());
        payload.put("open_alerts", alerts.stream().filter(a -> "OPEN".equals(a.getStatus())).count());
        payload.put("inspections_total", inspections.size());
        payload.put("verified_evidence", evidence.stream().filter(e -> "VERIFIED".equals(e.getVerificationStatus().name())).count());
        payload.put("compliance_overall_status", latestCompliance != null ? latestCompliance.getOverallStatus() : "NOT_ASSESSED");
        payload.put("compliance_decision_status", latestCompliance != null ? latestCompliance.getDecisionStatus() : "NONE");
        payload.put("corrective_actions_total", correctiveActions.size());
        payload.put("detectree2_datasets_total", treeDatasets.size());
        payload.put("detectree2_latest_crown_count", treeRuns.isEmpty() ? null : treeRuns.get(0).getDetectionCount());
        payload.put("detectree2_anomalies_pending", treeAnomalies.stream().filter(a -> "PENDING_REVIEW".equals(a.getVerificationStatus())).count());

        String finalTitle = (title != null && !title.isBlank()) ? title : rType + " - " + project.getName();
        String aiSummary = String.format(
                "AI-Assisted Summary (traceable to persisted records): Project %s has %d obligation(s), %d field inspection(s), and Phase 8 compliance status %s.",
                project.getName(), obligations.size(), inspections.size(),
                latestCompliance != null ? latestCompliance.getOverallStatus() : "NOT_ASSESSED");

        EnvironmentalReport report = reportRepository.save(EnvironmentalReport.builder()
                .projectId(projectId)
                .organizationId(project.getOrganizationId())
                .templateId(template != null ? template.getId() : null)
                .reportType(rType)
                .title(finalTitle)
                .versionNumber(nextVersion)
                .previousVersionId(previousVersionId)
                .reviewStatus("DRAFT")
                .sourceReferencesJson(sources)
                .reportPayloadJson(payload)
                .aiSummary(aiSummary)
                .generatedBy(tenantContext.currentUserId())
                .build());

        byte[] pdfBytes = buildStructuredReportPdf(project, report, template, obligations, complianceResults, correctiveActions, alerts);
        String objKey = String.format("tenants/%s/projects/%s/reports/%s-v%d.pdf",
                project.getOrganizationId(), projectId, report.getId(), nextVersion);
        objectStorageService.upload(objKey, pdfBytes, "application/pdf");
        report.setStorageObjectKey(objKey);
        report.setFileHashSha256(Sha256Util.sha256Hex(pdfBytes));
        reportRepository.save(report);

        historyRepository.save(ReportGenerationHistory.builder()
                .reportId(report.getId())
                .projectId(projectId)
                .action("GENERATED")
                .previousStatus(null)
                .newStatus("DRAFT")
                .actorId(tenantContext.currentUserId())
                .comments("Generated report version " + nextVersion)
                .build());

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "ENVIRONMENTAL_REPORT_GENERATED", "EnvironmentalReport", report.getId().toString(),
                Map.of("report_type", rType, "version", nextVersion));
        return report;
    }

    @Transactional(readOnly = true)
    public List<EnvironmentalReport> listReports(UUID projectId, String reportType, String reviewStatus, Boolean includeArchived) {
        List<EnvironmentalReport> base;
        if (projectId != null) {
            projectService.getProjectEntityAuthorized(projectId);
            base = reportRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        } else if (tenantContext.isElevatedAuthority()) {
            base = reportRepository.findAll();
        } else {
            base = reportRepository.findByOrganizationIdOrderByCreatedAtDesc(tenantContext.currentOrganizationId());
        }
        return base.stream()
                .filter(r -> Boolean.TRUE.equals(includeArchived) || !Boolean.TRUE.equals(r.getIsArchived()))
                .filter(r -> reportType == null || reportType.isBlank() || reportType.equalsIgnoreCase(r.getReportType()))
                .filter(r -> reviewStatus == null || reviewStatus.isBlank() || reviewStatus.equalsIgnoreCase(r.getReviewStatus()))
                .toList();
    }

    @Transactional(readOnly = true)
    public EnvironmentalReport getReportAuthorized(UUID reportId) {
        EnvironmentalReport report = reportRepository.findById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException("Report not found"));
        tenantContext.assertOrganizationAccess(report.getOrganizationId());
        return report;
    }

    @Transactional(readOnly = true)
    public byte[] downloadReportPdf(UUID reportId) {
        EnvironmentalReport report = getReportAuthorized(reportId);
        if (report.getStorageObjectKey() == null) {
            throw new ResourceNotFoundException("PDF file not generated for report");
        }
        try (var in = objectStorageService.download(report.getStorageObjectKey())) {
            return in.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read stored report PDF", e);
        }
    }

    @Transactional
    public EnvironmentalReport submitForReview(UUID reportId, String comments) {
        return transitionReport(reportId, "SUBMIT_REVIEW", "PENDING_REVIEW", comments);
    }

    @Transactional
    public EnvironmentalReport approveReport(UUID reportId, String comments) {
        return transitionReport(reportId, "APPROVE", "APPROVED", comments);
    }

    @Transactional
    public EnvironmentalReport rejectReport(UUID reportId, String comments) {
        return transitionReport(reportId, "REJECT", "REJECTED", comments);
    }

    @Transactional
    public EnvironmentalReport archiveReport(UUID reportId) {
        EnvironmentalReport r = getReportAuthorized(reportId);
        r.setIsArchived(true);
        return reportRepository.save(r);
    }

    @Transactional
    public ReportTemplate createTemplate(ReportTemplate req) {
        UUID orgId = tenantContext.currentOrganizationId();
        return templateRepository.save(ReportTemplate.builder()
                .organizationId(orgId)
                .name(req.getName())
                .departmentBranding(req.getDepartmentBranding())
                .headerTitle(req.getHeaderTitle())
                .footerText(req.getFooterText())
                .requiredSectionsJson(req.getRequiredSectionsJson())
                .applicableReportTypesJson(req.getApplicableReportTypesJson())
                .isActive(true)
                .createdBy(tenantContext.currentUserId())
                .build());
    }

    @Transactional(readOnly = true)
    public List<ReportTemplate> listTemplates() {
        if (tenantContext.isElevatedAuthority()) {
            return templateRepository.findAll();
        }
        return templateRepository.findByOrganizationIdOrderByCreatedAtDesc(tenantContext.currentOrganizationId());
    }

    private EnvironmentalReport transitionReport(UUID reportId, String action, String newStatus, String comments) {
        EnvironmentalReport r = getReportAuthorized(reportId);
        if ("APPROVED".equals(r.getReviewStatus())) {
            throw new BadRequestException("Approved reports are immutable; create a new revision instead.");
        }
        String prev = r.getReviewStatus();
        r.setReviewStatus(newStatus);
        r.setReviewedBy(tenantContext.currentUserId());
        r.setReviewedAt(OffsetDateTime.now());
        r.setReviewComments(comments);
        reportRepository.save(r);

        historyRepository.save(ReportGenerationHistory.builder()
                .reportId(reportId)
                .projectId(r.getProjectId())
                .action(action)
                .previousStatus(prev)
                .newStatus(newStatus)
                .actorId(tenantContext.currentUserId())
                .comments(comments)
                .build());

        auditService.record(tenantContext.currentUserId(), r.getOrganizationId(),
                "REPORT_" + action, "EnvironmentalReport", reportId.toString(),
                Map.of("previous_status", prev, "new_status", newStatus));
        return r;
    }

    private byte[] buildStructuredReportPdf(
            Project project,
            EnvironmentalReport report,
            ReportTemplate template,
            List<EnvironmentalObligation> obligations,
            List<ComplianceObligationResult> complianceResults,
            List<CorrectiveAction> correctiveActions,
            List<EnvironmentalRiskAlert> alerts
    ) {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);

            // Cover Page
            PDPage cover = new PDPage(PDRectangle.A4);
            doc.addPage(cover);
            try (PDPageContentStream cs = new PDPageContentStream(doc, cover)) {
                drawLine(cs, bold, 11, 50, 780, template != null && template.getDepartmentBranding() != null
                        ? template.getDepartmentBranding() : "RITAM Environmental Intelligence Platform");
                drawLine(cs, bold, 20, 50, 720, safeAscii(report.getTitle()));
                drawLine(cs, regular, 12, 50, 690, "Report Type: " + report.getReportType() + " | Version: v" + report.getVersionNumber());
                drawLine(cs, regular, 12, 50, 670, "Project: " + safeAscii(project.getName()) + " (" + project.getId() + ")");
                drawLine(cs, regular, 12, 50, 650, "Generated At: " + OffsetDateTime.now());
                drawLine(cs, regular, 10, 50, 620, "Status: " + report.getReviewStatus() + " (Source-linked authoritative record)");
                drawLine(cs, regular, 9, 50, 50, template != null && template.getFooterText() != null
                        ? safeAscii(template.getFooterText()) : "RITAM Official Traceable Environmental Record | Page 1");
            }

            // Content Page
            PDPage body = new PDPage(PDRectangle.A4);
            doc.addPage(body);
            try (PDPageContentStream cs = new PDPageContentStream(doc, body)) {
                float y = 780f;
                drawLine(cs, bold, 14, 50, y, "Executive Summary & Authoritative Findings");
                y -= 24;
                drawLine(cs, regular, 10, 50, y, safeAscii(report.getAiSummary() != null ? report.getAiSummary() : ""));
                y -= 24;
                drawLine(cs, bold, 12, 50, y, "Obligations (" + obligations.size() + ") & Compliance Decisions (" + complianceResults.size() + ")");
                y -= 18;
                for (ComplianceObligationResult cr : complianceResults) {
                    if (y < 90) break;
                    String row = String.format("- [%s] Status: %s | Evidence: %s | Method: %s",
                            cr.getRuleType(), cr.getComplianceStatus(), cr.getEvidenceSufficiency(),
                            cr.getCalculationMethod() != null ? cr.getCalculationMethod() : "RULE");
                    drawLine(cs, regular, 9, 55, y, safeAscii(row));
                    y -= 14;
                }
                y -= 12;
                drawLine(cs, bold, 12, 50, y, "Open Alerts (" + alerts.size() + ") & Corrective Actions (" + correctiveActions.size() + ")");
                y -= 18;
                for (CorrectiveAction ca : correctiveActions) {
                    if (y < 70) break;
                    drawLine(cs, regular, 9, 55, y, safeAscii("- " + ca.getTitle() + " [" + ca.getStatus() + "]"));
                    y -= 14;
                }
                drawLine(cs, regular, 9, 50, 50, "RITAM Official Traceable Environmental Record | Page 2");
            }

            doc.save(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to render PDF report", ex);
        }
    }

    private static void drawLine(PDPageContentStream cs, PDType1Font font, float size, float x, float y, String text) throws IOException {
        cs.beginText();
        cs.setFont(font, size);
        cs.newLineAtOffset(x, y);
        cs.showText(text.length() > 95 ? text.substring(0, 95) + "..." : text);
        cs.endText();
    }

    private static String safeAscii(String s) {
        return s == null ? "" : s.replaceAll("[^\\x20-\\x7E]", " ");
    }
}
