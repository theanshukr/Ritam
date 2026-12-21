package com.ritam.reports.service;

import com.ritam.baseline.dto.BaselineDtos.BaselineResponse;
import com.ritam.baseline.service.BaselineService;
import com.ritam.compliance.dto.ComplianceDtos.ObligationComplianceDetail;
import com.ritam.compliance.dto.ComplianceDtos.ProjectComplianceResponse;
import com.ritam.compliance.service.ComplianceService;
import com.ritam.evidence.dto.EvidenceDtos.EvidenceResponse;
import com.ritam.evidence.service.EvidenceService;
import com.ritam.mitigation.dto.MitigationDtos.ActionResponse;
import com.ritam.mitigation.service.MitigationService;
import com.ritam.monitoring.dto.MonitoringDtos.ChangeEventResponse;
import com.ritam.monitoring.service.MonitoringService;
import com.ritam.obligation.dto.ObligationDtos.ObligationResponse;
import com.ritam.obligation.service.ObligationService;
import com.ritam.project.entity.Project;
import com.ritam.project.service.ProjectService;
import com.ritam.satellite.dto.SatelliteDtos.SatelliteHistoryItem;
import com.ritam.satellite.service.SatelliteService;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ReportService {

    private final ProjectService projectService;
    private final BaselineService baselineService;
    private final ObligationService obligationService;
    private final SatelliteService satelliteService;
    private final MonitoringService monitoringService;
    private final EvidenceService evidenceService;
    private final MitigationService mitigationService;
    private final ComplianceService complianceService;

    @Transactional
    public Map<String, Object> getSummaryReport(UUID projectId) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        List<BaselineResponse> baselines = baselineService.listByProject(projectId);
        List<ObligationResponse> obligations = obligationService.listByProject(projectId);
        List<SatelliteHistoryItem> scenes = satelliteService.getHistory(projectId);
        List<ChangeEventResponse> changeEvents = monitoringService.listChangeEvents(projectId);
        List<EvidenceResponse> evidence = evidenceService.list(projectId);
        List<ActionResponse> actions = mitigationService.list(projectId);
        ProjectComplianceResponse compliance = complianceService.evaluateProjectCompliance(projectId);

        Map<String, Object> report = new LinkedHashMap<>();
        report.put("project_id", project.getId());
        report.put("name", project.getName());
        report.put("status", project.getStatus());
        report.put("area_hectares", project.getAreaHectares());
        report.put("compliance", compliance);
        report.put("baselines_count", baselines.size());
        report.put("obligations_count", obligations.size());
        report.put("satellite_observations_count", scenes.size());
        report.put("change_events_count", changeEvents.size());
        report.put("mitigation_actions_count", actions.size());
        report.put("evidence_records_count", evidence.size());
        report.put("latest_evidence", evidence.isEmpty() ? null : evidence.get(0));
        report.put("generated_at", OffsetDateTime.now());
        return report;
    }

    @Transactional
    public Map<String, Object> getComplianceReport(UUID projectId) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        ProjectComplianceResponse overall = complianceService.evaluateProjectCompliance(projectId);
        List<ObligationComplianceDetail> details = complianceService.evaluateProjectObligations(projectId);

        Map<String, Object> report = new LinkedHashMap<>();
        report.put("project_id", project.getId());
        report.put("project_name", project.getName());
        report.put("summary", overall);
        report.put("obligations", details);
        report.put("generated_at", OffsetDateTime.now());
        return report;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getEvidenceReport(UUID projectId) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        List<EvidenceResponse> evidence = evidenceService.list(projectId);

        Map<String, Object> report = new LinkedHashMap<>();
        report.put("project_id", project.getId());
        report.put("project_name", project.getName());
        report.put("total_records", evidence.size());
        report.put("records", evidence);
        report.put("generated_at", OffsetDateTime.now());
        return report;
    }

    @Transactional
    public byte[] exportProjectPdf(UUID projectId) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        ProjectComplianceResponse compliance = complianceService.evaluateProjectCompliance(projectId);
        List<ObligationResponse> obligations = obligationService.listByProject(projectId);
        List<ChangeEventResponse> events = monitoringService.listChangeEvents(projectId);
        List<ActionResponse> actions = mitigationService.list(projectId);
        List<EvidenceResponse> evidence = evidenceService.list(projectId);

        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);

            PDType1Font boldFont = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            PDType1Font regularFont = new PDType1Font(Standard14Fonts.FontName.HELVETICA);

            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                float y = 780f;
                cs.beginText();
                cs.setFont(boldFont, 16);
                cs.newLineAtOffset(50, y);
                cs.showText("RITAM Environmental Compliance & Verification Report");
                cs.endText();

                y -= 28;
                y = writeLine(cs, regularFont, 11, y, "Project: " + safe(project.getName()) + " (" + project.getId() + ")");
                y = writeLine(cs, regularFont, 11, y, "Status: " + project.getStatus() + " | Area: " + String.format("%.2f ha", project.getAreaHectares() != null ? project.getAreaHectares() : 0.0));
                y = writeLine(cs, regularFont, 11, y, "Generated At: " + OffsetDateTime.now());

                y -= 14;
                y = writeLine(cs, boldFont, 13, y, "1. Compliance Summary");
                y = writeLine(cs, regularFont, 10, y, "Overall Status: " + compliance.complianceStatus());
                y = writeLine(cs, regularFont, 10, y, "Verified-Obligation Coverage KPI: " + compliance.verifiedObligationCoveragePct() + "% (" + compliance.coveredObligations() + "/" + compliance.totalObligations() + ")");
                y = writeLine(cs, regularFont, 10, y, "Obligations: Total=" + compliance.totalObligations() + ", Verified=" + compliance.verifiedObligations() + ", Pending=" + compliance.pendingObligations() + ", Overdue=" + compliance.overdueObligations());
                y = writeLine(cs, regularFont, 10, y, "Trees: Target=" + compliance.targetTrees() + ", Verified=" + compliance.verifiedTrees() + ", Surviving=" + compliance.survivingTrees() + " (Survival=" + compliance.survivalRate() + "%)");

                y -= 14;
                y = writeLine(cs, boldFont, 13, y, "2. Environmental Obligations (" + obligations.size() + ")");
                for (ObligationResponse o : obligations.stream().limit(8).toList()) {
                    y = writeLine(cs, regularFont, 9, y, "- [" + o.status() + "] " + o.category() + ": " + truncate(o.description(), 75));
                }

                y -= 14;
                y = writeLine(cs, boldFont, 13, y, "3. Monitoring & Mitigation (" + events.size() + " alerts, " + actions.size() + " actions)");
                for (ChangeEventResponse e : events.stream().limit(5).toList()) {
                    y = writeLine(cs, regularFont, 9, y, "- Alert [" + e.severity() + "/" + e.status() + "] " + e.changeType() + " delta=" + e.ndviDelta());
                }

                y -= 14;
                y = writeLine(cs, boldFont, 13, y, "4. Evidence Integrity (" + evidence.size() + " records)");
                for (EvidenceResponse ev : evidence.stream().limit(5).toList()) {
                    y = writeLine(cs, regularFont, 9, y, "- [" + ev.verificationStatus() + "] " + ev.evidenceType() + " SHA256=" + truncate(ev.fileHashSha256(), 24));
                }
            }

            doc.save(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to generate PDF report", ex);
        }
    }

    private float writeLine(PDPageContentStream cs, PDType1Font font, float size, float y, String text) throws IOException {
        if (y < 60) return y;
        cs.beginText();
        cs.setFont(font, size);
        cs.newLineAtOffset(50, y);
        cs.showText(text.replaceAll("[\\r\\n\\t]", " "));
        cs.endText();
        return y - (size + 5);
    }

    private String safe(String s) {
        return s != null ? s : "";
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 3) + "...";
    }
}
