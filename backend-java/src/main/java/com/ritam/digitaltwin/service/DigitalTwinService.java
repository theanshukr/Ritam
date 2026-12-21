package com.ritam.digitaltwin.service;

import com.ritam.audit.service.AuditService;
import com.ritam.baseline.entity.SpatialBaseline;
import com.ritam.baseline.entity.SpatialBaselineVersion;
import com.ritam.baseline.repository.SpatialBaselineRepository;
import com.ritam.baseline.repository.SpatialBaselineVersionRepository;
import com.ritam.change.entity.EnvironmentalChangeAssessment;
import com.ritam.change.entity.EnvironmentalChangeMetric;
import com.ritam.change.entity.EnvironmentalChangeZone;
import com.ritam.change.repository.EnvironmentalChangeAssessmentRepository;
import com.ritam.change.repository.EnvironmentalChangeMetricRepository;
import com.ritam.change.repository.EnvironmentalChangeZoneRepository;
import com.ritam.common.util.GeoJsonUtil;
import com.ritam.communication.entity.DepartmentalCommunication;
import com.ritam.communication.repository.DepartmentalCommunicationRepository;
import com.ritam.compliance.entity.ComplianceAssessment;
import com.ritam.compliance.entity.CorrectiveAction;
import com.ritam.compliance.repository.ComplianceAssessmentRepository;
import com.ritam.compliance.repository.CorrectiveActionRepository;
import com.ritam.digitaltwin.dto.DigitalTwinDtos.*;
import com.ritam.digitaltwin.entity.DigitalTwinSnapshot;
import com.ritam.digitaltwin.entity.LifecycleEvent;
import com.ritam.digitaltwin.repository.DigitalTwinSnapshotRepository;
import com.ritam.digitaltwin.repository.LifecycleEventRepository;
import com.ritam.document.entity.ProjectDocument;
import com.ritam.document.repository.ProjectDocumentRepository;
import com.ritam.evidence.entity.EvidenceRecord;
import com.ritam.evidence.entity.EvidenceVerificationStatus;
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
import com.ritam.reports.repository.EnvironmentalReportRepository;
import com.ritam.risk.entity.EnvironmentalRiskAlert;
import com.ritam.risk.entity.EnvironmentalRiskAssessment;
import com.ritam.risk.repository.EnvironmentalRiskAlertRepository;
import com.ritam.risk.repository.EnvironmentalRiskAssessmentRepository;
import com.ritam.satellite.entity.SatelliteObservation;
import com.ritam.satellite.repository.SatelliteObservationRepository;
import com.ritam.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;

@Service
@RequiredArgsConstructor
public class DigitalTwinService {

    private final ProjectService projectService;
    private final ProjectDocumentRepository documentRepository;
    private final EnvironmentalObligationRepository obligationRepository;
    private final ProjectGeometryRepository geometryRepository;
    private final SpatialBaselineRepository baselineRepository;
    private final SpatialBaselineVersionRepository baselineVersionRepository;
    private final SatelliteObservationRepository satelliteObservationRepository;
    private final EnvironmentalChangeAssessmentRepository changeAssessmentRepository;
    private final EnvironmentalChangeMetricRepository changeMetricRepository;
    private final EnvironmentalChangeZoneRepository changeZoneRepository;
    private final EnvironmentalRiskAssessmentRepository riskAssessmentRepository;
    private final EnvironmentalRiskAlertRepository riskAlertRepository;
    private final FieldInspectionRepository inspectionRepository;
    private final EvidenceRecordRepository evidenceRecordRepository;
    private final ComplianceAssessmentRepository complianceAssessmentRepository;
    private final CorrectiveActionRepository correctiveActionRepository;
    private final EnvironmentalReportRepository reportRepository;
    private final DepartmentalCommunicationRepository communicationRepository;
    private final LifecycleEventRepository lifecycleEventRepository;
    private final DigitalTwinSnapshotRepository snapshotRepository;
    private final TenantContext tenantContext;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public Map<String, Object> getDigitalTwinOverview(UUID projectId) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        List<EnvironmentalObligation> obligations = obligationRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        List<SpatialBaseline> baselines = baselineRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        Optional<SpatialBaseline> approvedBaseline = baselines.stream().filter(b -> "APPROVED".equalsIgnoreCase(b.getStatus())).findFirst();
        SpatialBaselineVersion bv = approvedBaseline.map(SpatialBaseline::getCurrentVersionId)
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
        ComplianceAssessment latestComp = complianceList.isEmpty() ? null : complianceList.get(0);
        List<CorrectiveAction> correctiveActions = correctiveActionRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        List<EnvironmentalReport> reports = reportRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        List<DepartmentalCommunication> comms = communicationRepository.findByProjectIdOrderByCreatedAtDesc(projectId);

        LifecycleGraphResponse lifecycle = buildLifecycleGraph(projectId);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("project", Map.of(
                "id", project.getId(),
                "name", project.getName(),
                "status", project.getStatus().name(),
                "areaHectares", project.getAreaHectares() != null ? project.getAreaHectares() : 0.0,
                "currentLifecycleStage", lifecycle.currentPositionLabel(),
                "nextPendingMilestone", lifecycle.nextPendingMilestone()
        ));
        out.put("environmentalHealth", Map.of(
                "baselineNdviMean", bv != null && bv.getNdviMean() != null ? bv.getNdviMean() : "UNAVAILABLE",
                "latestNdviMean", latestMetric != null && latestMetric.getCurrentNdviMean() != null ? latestMetric.getCurrentNdviMean() : "UNAVAILABLE",
                "ndviDeltaMean", latestMetric != null && latestMetric.getNdviDeltaMean() != null ? latestMetric.getNdviDeltaMean() : "UNAVAILABLE",
                "satelliteObservationsCount", satObs.size(),
                "latestSatelliteDate", satObs.isEmpty() ? "UNAVAILABLE" : satObs.get(0).getAcquisitionDate()
        ));
        out.put("compliance", Map.of(
                "overallStatus", latestComp != null ? latestComp.getOverallStatus() : "NOT_ASSESSED",
                "decisionStatus", latestComp != null ? latestComp.getDecisionStatus() : "NONE",
                "totalObligations", obligations.size(),
                "compliantCount", latestComp != null ? latestComp.getCompliantCount() : 0,
                "partiallyCompliantCount", latestComp != null ? latestComp.getPartiallyCompliantCount() : 0,
                "nonCompliantCount", latestComp != null ? latestComp.getNonCompliantCount() : 0,
                "insufficientEvidenceCount", latestComp != null ? latestComp.getInsufficientEvidenceCount() : 0,
                "correctiveActionsCount", correctiveActions.size()
        ));
        out.put("inspections", Map.of(
                "totalInspections", inspections.size(),
                "completedInspections", inspections.stream().filter(i -> "VERIFIED".equals(i.getStatus()) || "CLOSED".equals(i.getStatus())).count(),
                "pendingInspections", inspections.stream().filter(i -> !"VERIFIED".equals(i.getStatus()) && !"CLOSED".equals(i.getStatus())).count(),
                "evidenceUploaded", evidence.size(),
                "verifiedEvidence", evidence.stream().filter(e -> e.getVerificationStatus() == EvidenceVerificationStatus.VERIFIED).count(),
                "rejectedEvidence", evidence.stream().filter(e -> e.getVerificationStatus() == EvidenceVerificationStatus.REJECTED).count()
        ));
        out.put("risks", Map.of(
                "latestRiskScore", risks.isEmpty() ? "UNAVAILABLE" : risks.get(0).getOverallRiskScore(),
                "latestRiskCategory", risks.isEmpty() ? "UNAVAILABLE" : risks.get(0).getRiskCategory(),
                "openAlerts", alerts.stream().filter(a -> "OPEN".equals(a.getStatus())).count(),
                "totalAlerts", alerts.size()
        ));
        out.put("reportingAndCommunication", Map.of(
                "reportsGenerated", reports.size(),
                "reportsApproved", reports.stream().filter(r -> "APPROVED".equals(r.getReviewStatus())).count(),
                "communicationsDispatched", comms.stream().filter(c -> "DISPATCHED".equals(c.getStatus()) || "ACKNOWLEDGED".equals(c.getStatus()) || "RESPONSE_RECEIVED".equals(c.getStatus())).count(),
                "acknowledgedCount", comms.stream().filter(c -> c.getAcknowledgedAt() != null).count()
        ));
        return out;
    }

    @Transactional(readOnly = true)
    public LifecycleGraphResponse buildLifecycleGraph(UUID projectId) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        List<LifecycleNodeDto> tenderTrack = new ArrayList<>();
        List<LifecycleNodeDto> envTrack = new ArrayList<>();

        // 1. Registered manual/external tender & custom lifecycle events
        List<LifecycleEvent> storedEvents = lifecycleEventRepository.findByProjectIdOrderByOccurredAtAscRecordedAtAsc(projectId);
        for (LifecycleEvent le : storedEvents) {
            LifecycleNodeDto node = new LifecycleNodeDto(
                    le.getId().toString(), le.getLifecycleTrack(), le.getLifecycleType(), le.getEventType(),
                    le.getEventTitle(), le.getEventDescription(), le.getSourcePhase(),
                    le.getSourceEntityType(), le.getSourceEntityId(),
                    le.getOccurredAt(), le.getRecordedAt(), le.getApprovedAt(),
                    le.getStatus(), "REGISTERED_OFFICER", le.getEvidenceReference(),
                    le.getDependsOnEventId() != null ? le.getDependsOnEventId().toString() : null,
                    le.getMetadataJson()
            );
            if ("TENDER".equalsIgnoreCase(le.getLifecycleTrack())) {
                tenderTrack.add(node);
            } else {
                envTrack.add(node);
            }
        }

        // If no tender events have been registered, honestly expose NOT_AVAILABLE tender anchor without inventing fake procurement dates
        if (tenderTrack.isEmpty()) {
            tenderTrack.add(new LifecycleNodeDto(
                    "tender-created-" + projectId, "TENDER", "PROCUREMENT", "TENDER_RECORD_NOT_AVAILABLE",
                    "Tender / Procurement Record (Not Registered)",
                    "No procurement/tender dates or contractor awards are recorded yet. Register verified milestones manually.",
                    "PROJECT_INIT", "Project", projectId.toString(),
                    null, project.getCreatedAt(), null,
                    "NOT_AVAILABLE", "PROPONENT", null, null, Map.of("project_name", project.getName())
            ));
        }

        // 2. Build Environmental Lifecycle Track strictly from real Phase 1-9 records
        String prevEnvNode = null;

        // Phase 1: Documents & Obligations
        List<ProjectDocument> docs = documentRepository.findByProjectIdOrderByUploadedAtDesc(projectId);
        if (!docs.isEmpty()) {
            ProjectDocument d = docs.get(docs.size() - 1);
            String nid = "env-doc-" + d.getId();
            envTrack.add(new LifecycleNodeDto(
                    nid, "ENVIRONMENTAL", "ENVIRONMENTAL", "EC_DOCUMENT_SUBMITTED",
                    "Environmental Clearance Document Uploaded",
                    "Uploaded " + d.getOriginalFilename(),
                    "PHASE_1", "ProjectDocument", d.getId().toString(),
                    d.getUploadedAt(), d.getUploadedAt(), null,
                    "COMPLETED", "DEVELOPER", d.getId().toString(), prevEnvNode, Map.of("filename", d.getOriginalFilename())
            ));
            prevEnvNode = nid;
        }

        List<EnvironmentalObligation> obligations = obligationRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        if (!obligations.isEmpty()) {
            String nid = "env-obligations-" + projectId;
            envTrack.add(new LifecycleNodeDto(
                    nid, "ENVIRONMENTAL", "ENVIRONMENTAL", "OBLIGATIONS_ACTIVE",
                    "Environmental Obligations Mapped (" + obligations.size() + ")",
                    "Extracted/registered project obligations.",
                    "PHASE_1", "EnvironmentalObligation", obligations.get(0).getId().toString(),
                    obligations.get(obligations.size() - 1).getCreatedAt(), obligations.get(0).getCreatedAt(), null,
                    "COMPLETED", "AUTHORITY", null, prevEnvNode, Map.of("count", obligations.size())
            ));
            prevEnvNode = nid;
        }

        // Phase 2: Geometry
        List<ProjectGeometry> geos = geometryRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        if (!geos.isEmpty()) {
            ProjectGeometry g = geos.get(0);
            boolean approved = "APPROVED".equalsIgnoreCase(g.getStatus());
            String nid = "env-geo-" + g.getId();
            envTrack.add(new LifecycleNodeDto(
                    nid, "ENVIRONMENTAL", "ENVIRONMENTAL", approved ? "BOUNDARY_APPROVED" : "BOUNDARY_SUBMITTED",
                    approved ? "Project Boundary Approved" : "Project Boundary Candidate",
                    "Boundary status: " + g.getStatus(),
                    "PHASE_2", "ProjectGeometry", g.getId().toString(),
                    g.getCreatedAt(), g.getCreatedAt(), approved ? g.getUpdatedAt() : null,
                    approved ? "COMPLETED" : "IN_PROGRESS", "AUTHORITY", null, prevEnvNode, Map.of("area_ha", g.getAreaHectares() != null ? g.getAreaHectares() : 0.0)
            ));
            prevEnvNode = nid;
        }

        // Phase 3: Baseline
        List<SpatialBaseline> baselines = baselineRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        if (!baselines.isEmpty()) {
            SpatialBaseline b = baselines.get(0);
            boolean approved = "APPROVED".equalsIgnoreCase(b.getStatus());
            String nid = "env-baseline-" + b.getId();
            envTrack.add(new LifecycleNodeDto(
                    nid, "ENVIRONMENTAL", "ENVIRONMENTAL", "BASELINE_ESTABLISHED",
                    approved ? "Spatial Baseline Approved" : "Spatial Baseline (" + b.getStatus() + ")",
                    "Baseline window: " + b.getBaselinePeriodStart() + " to " + b.getBaselinePeriodEnd(),
                    "PHASE_3", "SpatialBaseline", b.getId().toString(),
                    b.getBaselinePeriodStart().atStartOfDay().atOffset(ZoneOffset.UTC), b.getCreatedAt(), approved ? b.getUpdatedAt() : null,
                    approved ? "COMPLETED" : "IN_PROGRESS", "AUTHORITY", null, prevEnvNode, Map.of("quality_flag", b.getQualityFlag())
            ));
            prevEnvNode = nid;
        }

        // Phase 4: Satellite Observations
        List<SatelliteObservation> satObs = satelliteObservationRepository.findByProjectIdOrderByAcquisitionDateDesc(projectId);
        if (!satObs.isEmpty()) {
            SatelliteObservation s = satObs.get(0);
            String nid = "env-sat-" + s.getId();
            envTrack.add(new LifecycleNodeDto(
                    nid, "ENVIRONMENTAL", "ENVIRONMENTAL", "SATELLITE_MONITORING",
                    "Satellite Observations Acquired (" + satObs.size() + ")",
                    "Latest scene: " + s.getSceneId(),
                    "PHASE_4", "SatelliteObservation", s.getId().toString(),
                    s.getAcquisitionDate(), s.getCreatedAt(), null,
                    "COMPLETED", "SYSTEM", s.getSceneId(), prevEnvNode, Map.of("mission", s.getMission().name())
            ));
            prevEnvNode = nid;
        }

        // Phase 5: Change Detection
        List<EnvironmentalChangeAssessment> changes = changeAssessmentRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        if (!changes.isEmpty()) {
            EnvironmentalChangeAssessment c = changes.get(0);
            String nid = "env-change-" + c.getId();
            envTrack.add(new LifecycleNodeDto(
                    nid, "ENVIRONMENTAL", "ENVIRONMENTAL", "CHANGE_DETECTED",
                    "Environmental Change Assessment (" + c.getStatus() + ")",
                    c.getTitle(),
                    "PHASE_5", "EnvironmentalChangeAssessment", c.getId().toString(),
                    c.getCompletedAt() != null ? c.getCompletedAt() : c.getCreatedAt(), c.getCreatedAt(), c.getReviewedAt(),
                    "COMPLETED".equals(c.getStatus()) ? "COMPLETED" : "IN_PROGRESS", "ANALYST", null, prevEnvNode, Map.of("evidence_quality", c.getEvidenceQuality())
            ));
            prevEnvNode = nid;
        }

        // Phase 6: Risk Intelligence
        List<EnvironmentalRiskAssessment> risks = riskAssessmentRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        if (!risks.isEmpty()) {
            EnvironmentalRiskAssessment r = risks.get(0);
            String nid = "env-risk-" + r.getId();
            envTrack.add(new LifecycleNodeDto(
                    nid, "ENVIRONMENTAL", "ENVIRONMENTAL", "RISK_ASSESSED",
                    "Risk Assessment (" + r.getRiskCategory() + " · " + r.getOverallRiskScore() + ")",
                    "Assessed " + r.getObligationsAssessed() + " obligations.",
                    "PHASE_6", "EnvironmentalRiskAssessment", r.getId().toString(),
                    r.getCreatedAt(), r.getCreatedAt(), r.getReviewedAt(),
                    "HIGH".equals(r.getRiskCategory()) || "CRITICAL".equals(r.getRiskCategory()) ? "REQUIRES_ATTENTION" : "COMPLETED",
                    "ANALYST", null, prevEnvNode, Map.of("score", r.getOverallRiskScore())
            ));
            prevEnvNode = nid;
        }

        // Phase 7: Field Inspections & Evidence
        List<FieldInspection> inspections = inspectionRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        if (!inspections.isEmpty()) {
            FieldInspection fi = inspections.get(0);
            String nid = "env-inspection-" + fi.getId();
            envTrack.add(new LifecycleNodeDto(
                    nid, "ENVIRONMENTAL", "INSPECTION", "FIELD_INSPECTION",
                    "Field Inspection: " + fi.getTitle(),
                    "Status: " + fi.getStatus(),
                    "PHASE_7", "FieldInspection", fi.getId().toString(),
                    fi.getCreatedAt(), fi.getCreatedAt(), fi.getVerifiedAt(),
                    "VERIFIED".equals(fi.getStatus()) || "CLOSED".equals(fi.getStatus()) ? "COMPLETED" : "IN_PROGRESS",
                    "FIELD_OFFICER", null, prevEnvNode, Map.of("priority", fi.getPriority())
            ));
            prevEnvNode = nid;
        }

        List<EvidenceRecord> evidence = evidenceRecordRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        if (!evidence.isEmpty()) {
            EvidenceRecord ev = evidence.get(0);
            boolean verified = ev.getVerificationStatus() == EvidenceVerificationStatus.VERIFIED;
            String nid = "env-evidence-" + ev.getId();
            envTrack.add(new LifecycleNodeDto(
                    nid, "ENVIRONMENTAL", "INSPECTION", verified ? "EVIDENCE_VERIFIED" : "EVIDENCE_UPLOADED",
                    verified ? "Ground Evidence Verified (" + evidence.size() + ")" : "Evidence Uploaded (" + evidence.size() + ")",
                    ev.getFileName(),
                    "PHASE_7", "EvidenceRecord", ev.getId().toString(),
                    ev.getCreatedAt(), ev.getCreatedAt(), ev.getVerifiedAt(),
                    verified ? "COMPLETED" : "PENDING", "AUTHORITY", ev.getObjectKey(), prevEnvNode, Map.of("sha256", ev.getFileHashSha256() != null ? ev.getFileHashSha256() : "")
            ));
            prevEnvNode = nid;
        }

        // Phase 8: Compliance Decision
        List<ComplianceAssessment> compList = complianceAssessmentRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        if (!compList.isEmpty()) {
            ComplianceAssessment ca = compList.get(0);
            boolean approved = "APPROVED".equals(ca.getDecisionStatus());
            String nid = "env-compliance-" + ca.getId();
            envTrack.add(new LifecycleNodeDto(
                    nid, "ENVIRONMENTAL", "COMPLIANCE", approved ? "COMPLIANCE_APPROVED" : "COMPLIANCE_ASSESSED",
                    "Compliance Decision: " + ca.getOverallStatus() + " (" + ca.getDecisionStatus() + ")",
                    ca.getCompliantCount() + "/" + ca.getTotalObligations() + " compliant.",
                    "PHASE_8", "ComplianceAssessment", ca.getId().toString(),
                    ca.getCreatedAt(), ca.getCreatedAt(), ca.getReviewedAt(),
                    approved ? "COMPLETED" : "IN_PROGRESS", "AUTHORITY", null, prevEnvNode, Map.of("overall_status", ca.getOverallStatus())
            ));
            prevEnvNode = nid;
        }

        // Phase 9: Reports & Departmental Communication
        List<EnvironmentalReport> reports = reportRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        if (!reports.isEmpty()) {
            EnvironmentalReport rep = reports.get(0);
            String nid = "env-report-" + rep.getId();
            envTrack.add(new LifecycleNodeDto(
                    nid, "ENVIRONMENTAL", "CLOSURE", "REPORT_GENERATED",
                    "Report: " + rep.getTitle(),
                    "Status: " + rep.getReviewStatus() + " (v" + rep.getVersionNumber() + ")",
                    "PHASE_9", "EnvironmentalReport", rep.getId().toString(),
                    rep.getCreatedAt(), rep.getCreatedAt(), rep.getReviewedAt(),
                    "APPROVED".equals(rep.getReviewStatus()) ? "COMPLETED" : "IN_PROGRESS", "AUTHORITY", rep.getStorageObjectKey(), prevEnvNode, Map.of("report_type", rep.getReportType())
            ));
            prevEnvNode = nid;
        }

        List<DepartmentalCommunication> comms = communicationRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        if (!comms.isEmpty()) {
            DepartmentalCommunication dc = comms.get(0);
            String nid = "env-comm-" + dc.getId();
            envTrack.add(new LifecycleNodeDto(
                    nid, "ENVIRONMENTAL", "CLOSURE", "DEPARTMENT_NOTIFIED",
                    "Departmental Communication: " + dc.getReferenceNumber(),
                    dc.getSubject() + " (" + dc.getStatus() + ")",
                    "PHASE_9", "DepartmentalCommunication", dc.getId().toString(),
                    dc.getDispatchedAt() != null ? dc.getDispatchedAt() : dc.getCreatedAt(), dc.getCreatedAt(), dc.getApprovedAt(),
                    "DISPATCHED".equals(dc.getStatus()) || "ACKNOWLEDGED".equals(dc.getStatus()) ? "COMPLETED" : "IN_PROGRESS",
                    "AUTHORITY", dc.getReferenceNumber(), prevEnvNode, Map.of("status", dc.getStatus())
            ));
        }

        String currentPos = envTrack.isEmpty() ? "PROJECT_INITIALIZED" : envTrack.get(envTrack.size() - 1).title();
        String nextMilestone = envTrack.stream()
                .filter(n -> !"COMPLETED".equals(n.status()))
                .map(LifecycleNodeDto::title)
                .findFirst()
                .orElse(compList.isEmpty() ? "Phase 8 Compliance Assessment" : "Project Environmental Closure");

        return new LifecycleGraphResponse(projectId, currentPos, nextMilestone, tenderTrack, envTrack);
    }

    @Transactional
    public LifecycleEvent registerLifecycleEvent(UUID projectId, RegisterLifecycleEventRequest req) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        LifecycleEvent saved = lifecycleEventRepository.save(LifecycleEvent.builder()
                .organizationId(project.getOrganizationId())
                .projectId(projectId)
                .tenderId(req.tenderId())
                .lifecycleTrack(req.lifecycleTrack() != null ? req.lifecycleTrack().toUpperCase() : "TENDER")
                .lifecycleType(req.lifecycleType() != null ? req.lifecycleType().toUpperCase() : "PROCUREMENT")
                .eventType(req.eventType() != null ? req.eventType() : "MILESTONE")
                .eventTitle(req.eventTitle())
                .eventDescription(req.eventDescription())
                .sourcePhase("MANUAL_MILESTONE")
                .occurredAt(req.occurredAt())
                .status(req.status() != null ? req.status().toUpperCase() : "COMPLETED")
                .responsibleUserId(tenantContext.currentUserId())
                .evidenceReference(req.evidenceReference())
                .build());
        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "DIGITAL_TWIN_LIFECYCLE_EVENT_REGISTERED", "LifecycleEvent", saved.getId().toString(),
                Map.of("track", saved.getLifecycleTrack(), "title", saved.getEventTitle()));
        return saved;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getEnvironmentalHistory(UUID projectId) {
        projectService.getProjectEntityAuthorized(projectId);
        List<SpatialBaseline> baselines = baselineRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        List<EnvironmentalChangeAssessment> changes = changeAssessmentRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        List<Map<String, Object>> ndviSeries = new ArrayList<>();
        for (SpatialBaseline b : baselines) {
            if (b.getCurrentVersionId() != null) {
                baselineVersionRepository.findById(b.getCurrentVersionId()).ifPresent(v -> ndviSeries.add(Map.of(
                        "label", "Baseline " + b.getBaselinePeriodStart(),
                        "date", b.getBaselinePeriodEnd().toString(),
                        "ndviMean", v.getNdviMean() != null ? v.getNdviMean() : 0.0,
                        "source", "PHASE_3_BASELINE"
                )));
            }
        }
        for (EnvironmentalChangeAssessment c : changes) {
            changeMetricRepository.findByAssessmentId(c.getId()).ifPresent(m -> {
                if (m.getCurrentNdviMean() != null) {
                    ndviSeries.add(Map.of(
                            "label", c.getTitle(),
                            "date", c.getPeriodEnd().toString(),
                            "ndviMean", m.getCurrentNdviMean(),
                            "ndviDelta", m.getNdviDeltaMean() != null ? m.getNdviDeltaMean() : 0.0,
                            "source", "PHASE_5_CHANGE_DETECTION"
                    ));
                }
            });
        }
        return Map.of("ndviTimeSeries", ndviSeries, "totalDataPoints", ndviSeries.size());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getSpatialLayers(UUID projectId) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        List<EnvironmentalChangeZone> zones = changeZoneRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        List<FieldInspection> inspections = inspectionRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        return Map.of(
                "projectBoundary", project.getBoundary() != null ? GeoJsonUtil.toGeoJson(project.getBoundary()) : Map.of(),
                "changeZonesCount", zones.size(),
                "inspectionPointsCount", inspections.stream().filter(i -> i.getTargetLocation() != null).count()
        );
    }

    @Transactional
    public DigitalTwinSnapshot captureSnapshot(UUID projectId, String label) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        Map<String, Object> overview = getDigitalTwinOverview(projectId);
        @SuppressWarnings("unchecked")
        Map<String, Object> comp = (Map<String, Object>) overview.get("compliance");
        @SuppressWarnings("unchecked")
        Map<String, Object> risks = (Map<String, Object>) overview.get("risks");
        @SuppressWarnings("unchecked")
        Map<String, Object> ins = (Map<String, Object>) overview.get("inspections");
        @SuppressWarnings("unchecked")
        Map<String, Object> health = (Map<String, Object>) overview.get("environmentalHealth");

        return snapshotRepository.save(DigitalTwinSnapshot.builder()
                .projectId(projectId)
                .organizationId(project.getOrganizationId())
                .snapshotLabel(label != null && !label.isBlank() ? label : "Snapshot " + OffsetDateTime.now())
                .overallComplianceStatus(String.valueOf(comp.get("overallStatus")))
                .overallRiskScore(risks.get("latestRiskScore") instanceof Number n ? n.doubleValue() : null)
                .latestNdviMean(health.get("latestNdviMean") instanceof Number n ? n.doubleValue() : null)
                .ndviDeltaMean(health.get("ndviDeltaMean") instanceof Number n ? n.doubleValue() : null)
                .totalObligations(((Number) comp.get("totalObligations")).intValue())
                .compliantObligations(((Number) comp.get("compliantCount")).intValue())
                .openRiskAlerts(((Number) risks.get("openAlerts")).intValue())
                .verifiedEvidenceCount(((Number) ins.get("verifiedEvidence")).intValue())
                .snapshotJson(overview)
                .createdBy(tenantContext.currentUserId())
                .build());
    }

    @Transactional(readOnly = true)
    public List<DigitalTwinSnapshot> listSnapshots(UUID projectId) {
        projectService.getProjectEntityAuthorized(projectId);
        return snapshotRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
    }
}
