package com.ritam.field.service;

import com.ritam.audit.service.AuditService;
import com.ritam.common.exception.BadRequestException;
import com.ritam.common.exception.ResourceNotFoundException;
import com.ritam.common.util.GeoJsonUtil;
import com.ritam.common.util.Sha256Util;
import com.ritam.evidence.dto.EvidenceDtos.EvidenceResponse;
import com.ritam.evidence.entity.EvidenceRecord;
import com.ritam.evidence.entity.EvidenceVerificationStatus;
import com.ritam.evidence.repository.EvidenceRecordRepository;
import com.ritam.evidence.service.EvidenceService;
import com.ritam.field.dto.FieldVerificationDtos.*;
import com.ritam.field.entity.*;
import com.ritam.field.repository.*;
import com.ritam.geospatial.entity.ProjectGeometry;
import com.ritam.geospatial.repository.ProjectGeometryRepository;
import com.ritam.integration.ai.VisionServiceClient;
import com.ritam.project.entity.Project;
import com.ritam.project.service.ProjectService;
import com.ritam.security.TenantContext;
import com.ritam.storage.ObjectStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.Point;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class FieldVerificationService {

    private final ProjectService projectService;
    private final ProjectGeometryRepository projectGeometryRepository;
    private final EvidenceRecordRepository evidenceRecordRepository;
    private final EvidenceService evidenceService;
    private final FieldInspectionRepository inspectionRepository;
    private final EvidenceValidationResultRepository validationResultRepository;
    private final VisionAnalysisJobRepository visionJobRepository;
    private final VisionDetectionRepository visionDetectionRepository;
    private final VisionSegmentationResultRepository visionSegmentationRepository;
    private final EvidenceObligationLinkRepository obligationLinkRepository;
    private final EvidenceVerificationHistoryRepository verificationHistoryRepository;
    private final VisionServiceClient visionServiceClient;
    private final ObjectStorageService objectStorageService;
    private final TenantContext tenantContext;
    private final AuditService auditService;

    @Transactional
    public InspectionDto createInspection(UUID projectId, CreateInspectionRequest req) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        Point targetPt = (req.targetLat() != null && req.targetLng() != null)
                ? GeoJsonUtil.createPoint(req.targetLng(), req.targetLat())
                : null;
        String initialStatus = req.assignedInspectorId() != null ? "ASSIGNED" : "CREATED";

        FieldInspection saved = inspectionRepository.save(FieldInspection.builder()
                .projectId(projectId)
                .organizationId(project.getOrganizationId())
                .obligationId(req.obligationId())
                .changeAssessmentId(req.changeAssessmentId())
                .riskAlertId(req.riskAlertId())
                .title(req.title())
                .instructions(req.instructions())
                .assignedInspectorId(req.assignedInspectorId())
                .createdBy(tenantContext.currentUserId())
                .targetLocation(targetPt)
                .priority(req.priority() != null ? req.priority() : "MEDIUM")
                .severity(req.severity() != null ? req.severity() : "MODERATE")
                .status(initialStatus)
                .deadline(req.deadline())
                .build());

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "FIELD_INSPECTION_CREATED", "FieldInspection", saved.getId().toString(),
                Map.of("project_id", projectId.toString(), "status", initialStatus));
        return toDto(saved);
    }

    @Transactional(readOnly = true)
    public List<InspectionDto> listInspections(UUID projectId) {
        projectService.getProjectEntityAuthorized(projectId);
        return inspectionRepository.findByProjectIdOrderByCreatedAtDesc(projectId).stream().map(this::toDto).toList();
    }

    @Transactional
    public InspectionDto assignInspector(UUID projectId, UUID inspectionId, UUID inspectorId) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        FieldInspection ins = getInspectionAuthorized(projectId, inspectionId);
        ins.setAssignedInspectorId(inspectorId);
        ins.setStatus("ASSIGNED");
        inspectionRepository.save(ins);
        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "FIELD_INSPECTION_ASSIGNED", "FieldInspection", inspectionId.toString(),
                Map.of("inspector_id", inspectorId.toString()));
        return toDto(ins);
    }

    @Transactional
    public InspectionDto updateInspectionStatus(UUID projectId, UUID inspectionId, InspectionStatusRequest req) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        FieldInspection ins = getInspectionAuthorized(projectId, inspectionId);
        String nextStatus = req.status();
        if (nextStatus == null || nextStatus.isBlank()) {
            throw new BadRequestException("Inspection status is required");
        }
        if (("VERIFIED".equalsIgnoreCase(nextStatus) || "REJECTED".equalsIgnoreCase(nextStatus) || "CLOSED".equalsIgnoreCase(nextStatus))
                && !tenantContext.isElevatedAuthority()) {
            throw new com.ritam.common.exception.ForbiddenException("Only AUTHORITY or ADMIN can verify, reject, or close inspections");
        }
        ins.setStatus(nextStatus.toUpperCase());
        if ("SUBMITTED".equalsIgnoreCase(nextStatus)) {
            ins.setSubmittedAt(OffsetDateTime.now());
        }
        if ("VERIFIED".equalsIgnoreCase(nextStatus) || "REJECTED".equalsIgnoreCase(nextStatus)) {
            ins.setVerifiedBy(tenantContext.currentUserId());
            ins.setVerifiedAt(OffsetDateTime.now());
            ins.setReviewerComments(req.comments());
        }
        inspectionRepository.save(ins);
        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "FIELD_INSPECTION_STATUS_UPDATED", "FieldInspection", inspectionId.toString(),
                Map.of("status", ins.getStatus()));
        return toDto(ins);
    }

    @Transactional
    public EvidenceValidationResult validateEvidence(UUID evidenceId, UUID inspectionId) {
        EvidenceRecord record = evidenceRecordRepository.findById(evidenceId)
                .orElseThrow(() -> new ResourceNotFoundException("Evidence record not found"));
        Project project = projectService.getProjectEntityAuthorized(record.getProjectId());

        List<String> warnings = new ArrayList<>();
        boolean sha256Verified = false;
        if (record.getObjectKey() != null) {
            try (var in = objectStorageService.download(record.getObjectKey())) {
                byte[] bytes = in.readAllBytes();
                String actualHash = Sha256Util.sha256Hex(bytes);
                sha256Verified = actualHash.equalsIgnoreCase(record.getFileHashSha256());
                if (!sha256Verified) {
                    warnings.add("SHA-256 checksum mismatch against stored object");
                }
            } catch (Exception e) {
                warnings.add("Unable to verify stored object integrity: " + e.getMessage());
            }
        }

        // Duplicate detection by SHA-256 within project
        long sameHashCount = record.getFileHashSha256() == null ? 0 :
                evidenceRecordRepository.findByProjectIdOrderByCreatedAtDesc(record.getProjectId()).stream()
                        .filter(e -> !e.getId().equals(record.getId())
                                && record.getFileHashSha256().equalsIgnoreCase(e.getFileHashSha256()))
                        .count();
        boolean isDuplicate = sameHashCount > 0;
        if (isDuplicate) {
            warnings.add("Duplicate file SHA-256 detected in project evidence vault");
        }

        // GPS & PostGIS/JTS boundary spatial check
        Boolean gpsValid = null;
        Boolean withinBoundary = null;
        if (record.getLocation() != null) {
            double lat = record.getLocation().getY();
            double lng = record.getLocation().getX();
            gpsValid = (lat >= -90.0 && lat <= 90.0 && lng >= -180.0 && lng <= 180.0);
            if (!gpsValid) {
                warnings.add("GPS coordinates out of valid range");
            } else {
                Geometry boundary = projectGeometryRepository.findByProjectIdOrderByCreatedAtDesc(project.getId())
                        .stream()
                        .filter(g -> "APPROVED".equalsIgnoreCase(g.getStatus()) && g.getApprovedGeometry() != null)
                        .map(ProjectGeometry::getApprovedGeometry)
                        .findFirst()
                        .orElse(project.getBoundary());
                if (boundary != null) {
                    withinBoundary = boundary.intersects(record.getLocation());
                    if (!withinBoundary) {
                        warnings.add("Evidence GPS coordinates fall outside approved project boundary");
                    }
                }
            }
        } else {
            warnings.add("No GPS coordinates supplied; metadata requires human review");
        }

        String status;
        if (!sha256Verified || Boolean.FALSE.equals(gpsValid)) {
            status = "FLAGGED";
        } else if (isDuplicate || Boolean.FALSE.equals(withinBoundary) || warnings.stream().anyMatch(w -> w.contains("No GPS"))) {
            status = "REQUIRES_REVIEW";
        } else {
            status = "VALID";
        }

        EvidenceValidationResult saved = validationResultRepository.save(EvidenceValidationResult.builder()
                .evidenceRecordId(evidenceId)
                .projectId(project.getId())
                .organizationId(project.getOrganizationId())
                .inspectionId(inspectionId)
                .validationStatus(status)
                .sha256Verified(sha256Verified)
                .isDuplicate(isDuplicate)
                .gpsValid(gpsValid)
                .withinApprovedBoundary(withinBoundary)
                .warningsJson(warnings)
                .validatedBy(tenantContext.currentUserId())
                .validatedAt(OffsetDateTime.now())
                .build());

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "EVIDENCE_VALIDATED", "EvidenceRecord", evidenceId.toString(),
                Map.of("validation_status", status, "is_duplicate", isDuplicate));
        return saved;
    }

    @Transactional
    @SuppressWarnings("unchecked")
    public VisionAnalysisSummaryDto runVisionAnalysis(UUID evidenceId, Double confidenceThreshold) {
        EvidenceRecord record = evidenceRecordRepository.findById(evidenceId)
                .orElseThrow(() -> new ResourceNotFoundException("Evidence record not found"));
        Project project = projectService.getProjectEntityAuthorized(record.getProjectId());
        if (record.getObjectKey() == null) {
            throw new BadRequestException("Evidence record has no stored file to analyze");
        }

        byte[] imageBytes;
        try (var in = objectStorageService.download(record.getObjectKey())) {
            imageBytes = in.readAllBytes();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to read original evidence bytes", ex);
        }

        long t0 = System.currentTimeMillis();
        Map<String, Object> raw;
        String status = "COMPLETED";
        try {
            raw = visionServiceClient.analyzeEvidence(imageBytes, record.getFileName(), confidenceThreshold);
        } catch (Exception ex) {
            log.warn("Vision service unavailable for evidence {}: {}", evidenceId, ex.getMessage());
            status = "FALLBACK_UNAVAILABLE";
            raw = Map.of(
                    "detection", Map.of(
                            "model_id", "PekingU/rtdetr_r50vd",
                            "license", "Apache-2.0",
                            "detections", List.of(),
                            "detection_count", 0
                    ),
                    "segmentation", Map.of(
                            "model_id", "facebook/sam2.1-hiera-tiny",
                            "license", "Apache-2.0",
                            "segments", List.of(),
                            "total_segmented_area_pct", 0.0
                    ),
                    "scientific_disclaimer", "Vision microservice unavailable; original evidence preserved safely."
            );
        }

        Map<String, Object> detMap = (Map<String, Object>) raw.getOrDefault("detection", Map.of());
        Map<String, Object> segMap = (Map<String, Object>) raw.getOrDefault("segmentation", Map.of());

        String annotatedKey = null;
        String annotatedUrl = null;
        String b64 = (String) raw.get("annotated_image_png_b64");
        if (b64 != null && !b64.isBlank()) {
            byte[] pngBytes = Base64.getDecoder().decode(b64);
            annotatedKey = String.format("tenants/%s/projects/%s/vision-annotated/%s.png",
                    project.getOrganizationId(), project.getId(), evidenceId);
            annotatedUrl = objectStorageService.upload(annotatedKey, pngBytes, "image/png");
        }

        List<Map<String, Object>> dets = (List<Map<String, Object>>) detMap.getOrDefault("detections", List.of());
        List<Map<String, Object>> segs = (List<Map<String, Object>>) segMap.getOrDefault("segments", List.of());
        int detCount = dets.size();
        double segAreaPct = segMap.get("total_segmented_area_pct") instanceof Number n ? n.doubleValue() : 0.0;
        String disclaimer = String.valueOf(raw.getOrDefault("scientific_disclaimer",
                "Image-level detections do not establish total project site tree count or legal compliance."));

        int treeCount = detMap.get("tree_count") instanceof Number n ? n.intValue() : 0;
        String modelVersion = String.valueOf(detMap.getOrDefault("model_version", "coco-pretrained-1.0"));
        String modelMode = String.valueOf(detMap.getOrDefault("model_mode", "COCO_PRETRAINED"));
        String uncertainty = detMap.get("uncertainty_indicator") != null ? String.valueOf(detMap.get("uncertainty_indicator")) : null;
        String inputMode = raw.get("input_mode") != null ? String.valueOf(raw.get("input_mode")) : "FIELD_PHOTO";
        String pipelineStatus = raw.get("pipeline_status") != null ? String.valueOf(raw.get("pipeline_status")) : status;
        boolean georefAvail = Boolean.TRUE.equals(raw.get("georeferencing_available"));
        String sourceCrs = raw.get("source_crs") != null ? String.valueOf(raw.get("source_crs")) : null;

        VisionAnalysisJob job = visionJobRepository.save(VisionAnalysisJob.builder()
                .evidenceRecordId(evidenceId)
                .projectId(project.getId())
                .organizationId(project.getOrganizationId())
                .detectorModelId(String.valueOf(detMap.getOrDefault("model_id", "PekingU/rtdetr_r50vd")))
                .detectorLicense(String.valueOf(detMap.getOrDefault("license", "Apache-2.0")))
                .modelVersion(modelVersion)
                .modelMode(modelMode)
                .inputMode(inputMode)
                .pipelineStatus(pipelineStatus)
                .treeCount(treeCount)
                .georeferencingAvailable(georefAvail)
                .uncertaintyIndicator(uncertainty)
                .sourceCrs(sourceCrs)
                .segmenterModelId(String.valueOf(segMap.getOrDefault("model_id", "facebook/sam2.1-hiera-tiny")))
                .segmenterLicense(String.valueOf(segMap.getOrDefault("license", "Apache-2.0")))
                .status(status)
                .detectionCount(detCount)
                .totalSegmentedAreaPct(segAreaPct)
                .annotatedObjectKey(annotatedKey)
                .annotatedStorageUrl(annotatedUrl)
                .aiSummary(String.format("Detected %d object(s) (%d tree-class) across %.2f%% segmented image area.", detCount, treeCount, segAreaPct))
                .scientificDisclaimer(disclaimer)
                .rawResponseJson(raw)
                .processingMs(System.currentTimeMillis() - t0)
                .build());

        for (Map<String, Object> d : dets) {
            List<Number> box = (List<Number>) d.get("bbox_xyxy");
            if (box != null && box.size() == 4) {
                visionDetectionRepository.save(VisionDetection.builder()
                        .visionJobId(job.getId())
                        .evidenceRecordId(evidenceId)
                        .className(String.valueOf(d.getOrDefault("class_name", "object")))
                        .detectionIdLabel(d.get("detection_id") != null ? String.valueOf(d.get("detection_id")) : null)
                        .isTreeClass(Boolean.TRUE.equals(d.get("is_tree_class")))
                        .confidence(((Number) d.getOrDefault("confidence", 0.0)).doubleValue())
                        .bboxX1(box.get(0).doubleValue())
                        .bboxY1(box.get(1).doubleValue())
                        .bboxX2(box.get(2).doubleValue())
                        .bboxY2(box.get(3).doubleValue())
                        .build());
            }
        }

        com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        for (Map<String, Object> s : segs) {
            org.locationtech.jts.geom.Geometry crownGeom = null;
            Object polyObj = s.get("polygon_geojson");
            if (polyObj instanceof Map<?, ?>) {
                try {
                    crownGeom = GeoJsonUtil.parseMultiPolygon(mapper.valueToTree(polyObj));
                } catch (Exception ex) {
                    log.warn("Skipping invalid crown polygon for evidence {}: {}", evidenceId, ex.getMessage());
                }
            }
            visionSegmentationRepository.save(VisionSegmentationResult.builder()
                    .visionJobId(job.getId())
                    .evidenceRecordId(evidenceId)
                    .promptIndex(((Number) s.getOrDefault("prompt_index", 0)).intValue())
                    .areaPixels(((Number) s.getOrDefault("area_pixels", 0)).intValue())
                    .areaPct(((Number) s.getOrDefault("area_pct", 0.0)).doubleValue())
                    .maskSource(String.valueOf(s.getOrDefault("mask_source", "SAM2_MASK")))
                    .segmentationIdLabel(s.get("segmentation_id") != null ? String.valueOf(s.get("segmentation_id")) : null)
                    .connectedComponents(s.get("connected_components") instanceof Number n ? n.intValue() : null)
                    .maskQuality(s.get("mask_quality") != null ? String.valueOf(s.get("mask_quality")) : null)
                    .crownPolygon(crownGeom)
                    .build());
        }

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "VISION_ANALYSIS_EXECUTED", "VisionAnalysisJob", job.getId().toString(),
                Map.of("evidence_id", evidenceId.toString(), "detections", detCount, "status", status));

        return new VisionAnalysisSummaryDto(
                job.getId(), evidenceId, job.getDetectorModelId(), job.getDetectorLicense(),
                job.getSegmenterModelId(), job.getSegmenterLicense(), job.getStatus(),
                job.getDetectionCount(), job.getTotalSegmentedAreaPct(), job.getAnnotatedStorageUrl(),
                job.getAiSummary(), job.getScientificDisclaimer(), dets, segs
        );
    }

    @Transactional(readOnly = true)
    public VisionAnalysisSummaryDto getVisionAnalysis(UUID evidenceId) {
        EvidenceRecord record = evidenceRecordRepository.findById(evidenceId)
                .orElseThrow(() -> new ResourceNotFoundException("Evidence record not found"));
        projectService.getProjectEntityAuthorized(record.getProjectId());
        VisionAnalysisJob job = visionJobRepository.findFirstByEvidenceRecordIdOrderByCreatedAtDesc(evidenceId)
                .orElseThrow(() -> new ResourceNotFoundException("No vision analysis found for evidence"));
        List<Map<String, Object>> dets = visionDetectionRepository.findByVisionJobId(job.getId()).stream()
                .map(d -> Map.<String, Object>of(
                        "class_name", d.getClassName(),
                        "confidence", d.getConfidence(),
                        "bbox_xyxy", List.of(d.getBboxX1(), d.getBboxY1(), d.getBboxX2(), d.getBboxY2())
                )).toList();
        List<Map<String, Object>> segs = visionSegmentationRepository.findByVisionJobId(job.getId()).stream()
                .map(s -> Map.<String, Object>of(
                        "prompt_index", s.getPromptIndex(),
                        "area_pixels", s.getAreaPixels(),
                        "area_pct", s.getAreaPct(),
                        "mask_source", s.getMaskSource()
                )).toList();
        return new VisionAnalysisSummaryDto(
                job.getId(), evidenceId, job.getDetectorModelId(), job.getDetectorLicense(),
                job.getSegmenterModelId(), job.getSegmenterLicense(), job.getStatus(),
                job.getDetectionCount(), job.getTotalSegmentedAreaPct(), job.getAnnotatedStorageUrl(),
                job.getAiSummary(), job.getScientificDisclaimer(), dets, segs
        );
    }

    @Transactional
    public EvidenceObligationLink linkEvidenceToObligation(UUID evidenceId, LinkObligationRequest req) {
        EvidenceRecord record = evidenceRecordRepository.findById(evidenceId)
                .orElseThrow(() -> new ResourceNotFoundException("Evidence record not found"));
        Project project = projectService.getProjectEntityAuthorized(record.getProjectId());
        if (req.obligationId() == null) {
            throw new BadRequestException("obligationId is required");
        }
        return obligationLinkRepository.findByEvidenceRecordIdAndObligationId(evidenceId, req.obligationId())
                .orElseGet(() -> obligationLinkRepository.save(EvidenceObligationLink.builder()
                        .evidenceRecordId(evidenceId)
                        .obligationId(req.obligationId())
                        .projectId(project.getId())
                        .inspectionId(req.inspectionId())
                        .linkedBy(tenantContext.currentUserId())
                        .rationale(req.rationale())
                        .build()));
    }

    @Transactional
    public EvidenceResponse reviewEvidence(UUID evidenceId, EvidenceReviewRequest req) {
        EvidenceRecord record = evidenceRecordRepository.findById(evidenceId)
                .orElseThrow(() -> new ResourceNotFoundException("Evidence record not found"));
        Project project = projectService.getProjectEntityAuthorized(record.getProjectId());
        String prev = record.getVerificationStatus().name();
        EvidenceVerificationStatus next = switch ((req.decision() != null ? req.decision() : "").toUpperCase()) {
            case "VERIFIED", "AUTHORITY_VERIFIED", "APPROVE" -> EvidenceVerificationStatus.VERIFIED;
            case "REJECTED", "REJECT" -> EvidenceVerificationStatus.REJECTED;
            default -> EvidenceVerificationStatus.PENDING_REVIEW;
        };
        record.setVerificationStatus(next);
        record.setVerifiedBy(tenantContext.currentUserId());
        record.setVerifiedAt(OffsetDateTime.now());
        record.setVerificationNotes(req.comments());
        evidenceRecordRepository.save(record);

        verificationHistoryRepository.save(EvidenceVerificationHistory.builder()
                .evidenceRecordId(evidenceId)
                .projectId(project.getId())
                .organizationId(project.getOrganizationId())
                .action("AUTHORITY_REVIEW")
                .previousStatus(prev)
                .newStatus(next.name())
                .reviewerId(tenantContext.currentUserId())
                .comments(req.comments())
                .build());

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "EVIDENCE_REVIEWED", "EvidenceRecord", evidenceId.toString(),
                Map.of("previous_status", prev, "new_status", next.name()));
        return evidenceService.getById(evidenceId);
    }

    @Transactional(readOnly = true)
    public List<EvidenceResponse> searchVault(UUID projectId, String evidenceType, String verificationStatus, UUID obligationId) {
        projectService.getProjectEntityAuthorized(projectId);
        Set<UUID> linkedObligationEvidence = null;
        if (obligationId != null) {
            linkedObligationEvidence = new HashSet<>();
            for (EvidenceObligationLink link : obligationLinkRepository.findByObligationId(obligationId)) {
                linkedObligationEvidence.add(link.getEvidenceRecordId());
            }
        }
        Set<UUID> finalLinked = linkedObligationEvidence;
        return evidenceRecordRepository.findByProjectIdOrderByCreatedAtDesc(projectId).stream()
                .filter(e -> evidenceType == null || evidenceType.isBlank() || evidenceType.equalsIgnoreCase(e.getEvidenceType()))
                .filter(e -> verificationStatus == null || verificationStatus.isBlank() || verificationStatus.equalsIgnoreCase(e.getVerificationStatus().name()))
                .filter(e -> finalLinked == null || finalLinked.contains(e.getId()) || obligationId.equals(e.getObligationId()))
                .map(e -> evidenceService.getById(e.getId()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<EvidenceVerificationHistory> getVerificationHistory(UUID evidenceId) {
        EvidenceRecord record = evidenceRecordRepository.findById(evidenceId)
                .orElseThrow(() -> new ResourceNotFoundException("Evidence record not found"));
        projectService.getProjectEntityAuthorized(record.getProjectId());
        return verificationHistoryRepository.findByEvidenceRecordIdOrderByCreatedAtDesc(evidenceId);
    }

    @Transactional(readOnly = true)
    public Optional<EvidenceValidationResult> getValidationResult(UUID evidenceId) {
        EvidenceRecord record = evidenceRecordRepository.findById(evidenceId)
                .orElseThrow(() -> new ResourceNotFoundException("Evidence record not found"));
        projectService.getProjectEntityAuthorized(record.getProjectId());
        return validationResultRepository.findFirstByEvidenceRecordIdOrderByCreatedAtDesc(evidenceId);
    }

    private FieldInspection getInspectionAuthorized(UUID projectId, UUID inspectionId) {
        return inspectionRepository.findById(inspectionId)
                .filter(i -> i.getProjectId().equals(projectId))
                .orElseThrow(() -> new ResourceNotFoundException("Field inspection not found"));
    }

    private InspectionDto toDto(FieldInspection i) {
        return new InspectionDto(
                i.getId(), i.getProjectId(), i.getObligationId(),
                i.getChangeAssessmentId(), i.getRiskAlertId(),
                i.getTitle(), i.getInstructions(), i.getAssignedInspectorId(),
                i.getTargetLocation() != null ? i.getTargetLocation().getY() : null,
                i.getTargetLocation() != null ? i.getTargetLocation().getX() : null,
                i.getPriority(), i.getSeverity(), i.getStatus(),
                i.getDeadline(), i.getSubmittedAt(), i.getVerifiedAt(),
                i.getReviewerComments(), i.getCreatedAt()
        );
    }
}
