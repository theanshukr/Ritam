package com.ritam.treeverification.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ritam.audit.service.AuditService;
import com.ritam.common.exception.BadRequestException;
import com.ritam.common.exception.ResourceNotFoundException;
import com.ritam.common.util.GeoJsonUtil;
import com.ritam.common.util.Sha256Util;
import com.ritam.field.dto.FieldVerificationDtos.CreateInspectionRequest;
import com.ritam.field.service.FieldVerificationService;
import com.ritam.integration.ai.VisionServiceClient;
import com.ritam.project.entity.Project;
import com.ritam.project.service.ProjectService;
import com.ritam.security.TenantContext;
import com.ritam.storage.ObjectStorageService;
import com.ritam.treeverification.entity.*;
import com.ritam.treeverification.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.Point;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class Detectree2VerificationService {

    private static final Set<String> ALLOWED_DATASET_TYPES = Set.of("HISTORICAL_BASELINE", "POST_COMPLETION");
    private static final Set<String> ALLOWED_REVIEW_STATUSES = Set.of(
            "PENDING_REVIEW", "FIELD_VERIFICATION_REQUIRED", "CONFIRMED_LOSS",
            "CONFIRMED_EXISTING", "CONFIRMED_NEW_PLANTING", "FALSE_POSITIVE",
            "INSUFFICIENT_EVIDENCE", "RESOLVED"
    );

    private final ProjectService projectService;
    private final ObjectStorageService storageService;
    private final VisionServiceClient visionServiceClient;
    private final FieldVerificationService fieldVerificationService;
    private final TreeVerificationDatasetRepository datasetRepository;
    private final TreeDetectionRunRepository runRepository;
    private final TreeCrownDetectionRepository detectionRepository;
    private final TreeCrownTemporalMatchRepository matchRepository;
    private final TreeChangeAnomalyRepository anomalyRepository;
    private final TreeVerificationReviewRepository reviewRepository;
    private final TreeComparisonAssessmentRepository comparisonAssessmentRepository;
    private final TenantContext tenantContext;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public record CompareRunsRequest(
            UUID historicalRunId,
            UUID currentRunId,
            UUID relatedObligationId,
            Double maxCentroidDistM,
            Double minMatchScore,
            Double minCoveragePct,
            Boolean skipCoregistration,
            String transformModel,
            Double maxRmseM
    ) {}

    public record ReviewAnomalyRequest(
            String newStatus,
            String comments,
            String evidenceReference,
            Boolean requestFieldInspection
    ) {}

    @Transactional
    @SuppressWarnings("unchecked")
    public TreeVerificationDataset uploadDataset(
            UUID projectId,
            String datasetType,
            LocalDate captureDate,
            String sourceProvider,
            MultipartFile file
    ) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Imagery file cannot be empty");
        }
        String normType = datasetType != null ? datasetType.trim().toUpperCase() : "";
        if (!ALLOWED_DATASET_TYPES.contains(normType)) {
            throw new BadRequestException("datasetType must be HISTORICAL_BASELINE or POST_COMPLETION");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (Exception ex) {
            throw new BadRequestException("Failed to read uploaded imagery");
        }

        String sha256 = Sha256Util.sha256Hex(bytes);
        boolean duplicate = datasetRepository.findByProjectIdOrderByCreatedAtDesc(projectId).stream()
                .anyMatch(d -> normType.equals(d.getDatasetType()) && sha256.equals(d.getImageChecksumSha256()));
        if (duplicate) {
            throw new BadRequestException("Duplicate imagery upload detected (matching SHA-256) for " + normType);
        }

        String orig = file.getOriginalFilename() != null ? file.getOriginalFilename() : "imagery.tif";
        String safeName = orig.replaceAll("[^a-zA-Z0-9._-]", "_");
        String objectKey = String.format("tenants/%s/projects/%s/tree-imagery/%s/%s-%s",
                project.getOrganizationId(), projectId, normType.toLowerCase(), UUID.randomUUID(), safeName);
        String url = storageService.upload(objectKey, bytes, file.getContentType());

        Map<String, Object> val;
        try {
            val = visionServiceClient.validateDetectree2Imagery(bytes, orig, 0.25);
        } catch (Exception ex) {
            log.warn("Vision imagery validator unavailable for {}: {}", projectId, ex.getMessage());
            val = Map.of(
                    "eligible_for_detectree2", false,
                    "quality_status", "VALIDATION_UNAVAILABLE",
                    "routing_target", "PENDING_SERVICE"
            );
        }

        Geometry footprint = parseGeometryMap(val.get("footprint_4326"));
        Geometry validFootprint = parseGeometryMap(val.get("valid_footprint_4326"));
        Geometry excludedNodataFootprint = parseGeometryMap(val.get("excluded_nodata_footprint_4326"));
        Double validCoveragePct = val.get("valid_coverage_pct") instanceof Number n ? n.doubleValue() : null;

        TreeVerificationDataset saved = datasetRepository.save(TreeVerificationDataset.builder()
                .organizationId(project.getOrganizationId())
                .projectId(projectId)
                .datasetType(normType)
                .captureDate(captureDate != null ? captureDate : LocalDate.now())
                .sourceProvider(sourceProvider != null && !sourceProvider.isBlank() ? sourceProvider : "UAV_ORTHOMOSAIC")
                .originalFilename(orig)
                .imageStorageKey(objectKey)
                .imageStorageUrl(url)
                .imageChecksumSha256(sha256)
                .imageGsdM(val.get("gsd_m") instanceof Number n ? n.doubleValue() : null)
                .crs(val.get("crs") != null ? String.valueOf(val.get("crs")) : null)
                .geotransformJson(val)
                .imageryQualityStatus(String.valueOf(val.getOrDefault("quality_status", "PENDING_VALIDATION")))
                .routingTarget(val.get("routing_target") != null ? String.valueOf(val.get("routing_target")) : null)
                .processingStatus(Boolean.TRUE.equals(val.get("eligible_for_detectree2")) ? "ELIGIBLE" : "INELIGIBLE")
                .footprint(footprint)
                .validFootprint(validFootprint)
                .excludedNodataFootprint(excludedNodataFootprint)
                .validCoveragePct(validCoveragePct)
                .createdBy(tenantContext.currentUserId())
                .build());

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "TREE_DATASET_UPLOADED", "TreeVerificationDataset", saved.getId().toString(),
                Map.of("dataset_type", normType, "quality_status", saved.getImageryQualityStatus(), "gsd_m", String.valueOf(saved.getImageGsdM())));
        return saved;
    }

    @Transactional(readOnly = true)
    public List<TreeVerificationDataset> listDatasets(UUID projectId) {
        projectService.getProjectEntityAuthorized(projectId);
        return datasetRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
    }

    @Transactional
    @SuppressWarnings("unchecked")
    public TreeDetectionRun runDetection(UUID projectId, UUID datasetId, Double confidenceThreshold) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        TreeVerificationDataset ds = datasetRepository.findById(datasetId)
                .filter(d -> d.getProjectId().equals(projectId))
                .orElseThrow(() -> new ResourceNotFoundException("Tree verification dataset not found"));

        if (!"ELIGIBLE".equalsIgnoreCase(ds.getImageryQualityStatus())) {
            throw new BadRequestException("Dataset is not eligible for Detectree2 crown detection (status: "
                    + ds.getImageryQualityStatus() + ", routing: " + ds.getRoutingTarget() + ")");
        }

        byte[] bytes;
        try (var in = storageService.download(ds.getImageStorageKey())) {
            bytes = in.readAllBytes();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to read stored imagery", ex);
        }

        double conf = confidenceThreshold != null ? confidenceThreshold : 0.35;
        Map<String, Object> resp;
        try {
            resp = visionServiceClient.detectDetectree2Crowns(bytes, ds.getOriginalFilename(), conf);
        } catch (Exception ex) {
            resp = Map.of("pipeline_status", "VISION_SERVICE_UNAVAILABLE", "crowns", List.of());
        }

        String status = String.valueOf(resp.getOrDefault("pipeline_status", "DETECTREE2_UNAVAILABLE"));
        Map<String, Object> modelStatus = resp.get("model_status") instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();

        TreeDetectionRun run = runRepository.save(TreeDetectionRun.builder()
                .organizationId(project.getOrganizationId())
                .projectId(projectId)
                .datasetId(datasetId)
                .modelName(String.valueOf(modelStatus.getOrDefault("model_name", "detectree2-230103_randresize_full")))
                .modelVersion(String.valueOf(modelStatus.getOrDefault("model_version", "230103_randresize_full")))
                .inferenceConfigJson(Map.of("confidence_threshold", conf))
                .detectionCount(resp.get("total_detected_crown_count") instanceof Number n ? n.intValue() : 0)
                .totalCrownAreaSqm(resp.get("total_crown_covered_area_sqm") instanceof Number n ? n.doubleValue() : 0.0)
                .averageCrownAreaSqm(resp.get("average_crown_area_sqm") instanceof Number n ? n.doubleValue() : 0.0)
                .medianCrownAreaSqm(resp.get("median_crown_area_sqm") instanceof Number n ? n.doubleValue() : 0.0)
                .rejectedDetections(resp.get("rejected_detections") instanceof Number n ? n.intValue() : 0)
                .processingDurationMs(resp.get("processing_ms") instanceof Number n ? n.longValue() : 0L)
                .runStatus(status)
                .build());

        List<Map<String, Object>> crowns = resp.get("crowns") instanceof List<?> l ? (List<Map<String, Object>>) l : List.of();
        for (Map<String, Object> c : crowns) {
            Geometry geom = null;
            if (c.get("crown_geometry") instanceof Map<?, ?> gm) {
                try {
                    geom = GeoJsonUtil.parseMultiPolygon(objectMapper.valueToTree(gm));
                } catch (Exception ignored) {}
            }
            Point centroid = null;
            if (c.get("centroid_4326") instanceof List<?> pt && pt.size() >= 2) {
                centroid = GeoJsonUtil.createPoint(((Number) pt.get(0)).doubleValue(), ((Number) pt.get(1)).doubleValue());
            }
            detectionRepository.save(TreeCrownDetection.builder()
                    .organizationId(project.getOrganizationId())
                    .projectId(projectId)
                    .datasetId(datasetId)
                    .detectionRunId(run.getId())
                    .label("detected_tree_crown")
                    .detectionConfidence(((Number) c.getOrDefault("confidence", 0.0)).doubleValue())
                    .crownAreaSqm(((Number) c.getOrDefault("crown_area_sqm", 0.0)).doubleValue())
                    .centroid(centroid)
                    .crownGeometry(geom)
                    .build());
        }

        ds.setProcessingStatus(status);
        datasetRepository.save(ds);
        return run;
    }

    @Transactional(readOnly = true)
    public List<TreeDetectionRun> listRuns(UUID projectId) {
        projectService.getProjectEntityAuthorized(projectId);
        return runRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listRunCrownsGeoJson(UUID projectId, UUID runId) {
        projectService.getProjectEntityAuthorized(projectId);
        return detectionRepository.findByDetectionRunIdOrderByDetectionConfidenceDesc(runId).stream()
                .filter(d -> d.getProjectId().equals(projectId))
                .map(d -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", d.getId());
                    m.put("label", d.getLabel());
                    m.put("confidence", d.getDetectionConfidence());
                    m.put("crown_area_sqm", d.getCrownAreaSqm());
                    m.put("centroid", GeoJsonUtil.toGeoJson(d.getCentroid()));
                    m.put("crown_geometry", GeoJsonUtil.toGeoJson(d.getCrownGeometry()));
                    return m;
                }).toList();
    }

    @Transactional
    @SuppressWarnings("unchecked")
    public Map<String, Object> compareRuns(UUID projectId, CompareRunsRequest req) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        TreeDetectionRun histRun = runRepository.findById(req.historicalRunId())
                .filter(r -> r.getProjectId().equals(projectId))
                .orElseThrow(() -> new ResourceNotFoundException("Historical detection run not found"));
        TreeDetectionRun currRun = runRepository.findById(req.currentRunId())
                .filter(r -> r.getProjectId().equals(projectId))
                .orElseThrow(() -> new ResourceNotFoundException("Post-completion detection run not found"));

        TreeVerificationDataset histDs = datasetRepository.findById(histRun.getDatasetId()).orElseThrow();
        TreeVerificationDataset currDs = datasetRepository.findById(currRun.getDatasetId()).orElseThrow();
        if (!currDs.getCaptureDate().isAfter(histDs.getCaptureDate())) {
            throw new BadRequestException("Post-completion captureDate must be strictly after historical baseline captureDate");
        }

        List<TreeCrownDetection> histDets = detectionRepository.findByDetectionRunIdOrderByDetectionConfidenceDesc(histRun.getId());
        List<TreeCrownDetection> currDets = detectionRepository.findByDetectionRunIdOrderByDetectionConfidenceDesc(currRun.getId());

        List<Map<String, Object>> histPayload = toCrownPayload(histDets);
        List<Map<String, Object>> currPayload = toCrownPayload(currDets);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("historical_crowns", histPayload);
        payload.put("current_crowns", currPayload);
        if (project.getBoundary() != null) {
            payload.put("project_boundary_geojson", GeoJsonUtil.toGeoJson(project.getBoundary()));
        }
        Geometry histValidGeom = histDs.getValidFootprint() != null ? histDs.getValidFootprint() : histDs.getFootprint();
        Geometry currValidGeom = currDs.getValidFootprint() != null ? currDs.getValidFootprint() : currDs.getFootprint();
        if (histValidGeom != null) {
            payload.put("baseline_valid_footprint_geojson", GeoJsonUtil.toGeoJson(histValidGeom));
        }
        if (currValidGeom != null) {
            payload.put("current_valid_footprint_geojson", GeoJsonUtil.toGeoJson(currValidGeom));
        }
        payload.put("max_centroid_dist_m", req.maxCentroidDistM() != null ? req.maxCentroidDistM() : 3.5);
        payload.put("min_match_score", req.minMatchScore() != null ? req.minMatchScore() : 0.45);
        payload.put("min_coverage_pct", req.minCoveragePct() != null ? req.minCoveragePct() : 20.0);

        Map<String, Object> regResult = null;
        if (!Boolean.TRUE.equals(req.skipCoregistration())) {
            try (var inH = storageService.download(histDs.getImageStorageKey());
                 var inC = storageService.download(currDs.getImageStorageKey())) {
                Map<String, Object> reg = visionServiceClient.coregisterDetectree2Imagery(
                        inH.readAllBytes(), histDs.getOriginalFilename(),
                        inC.readAllBytes(), currDs.getOriginalFilename(),
                        req.transformModel() != null ? req.transformModel() : "similarity",
                        req.maxRmseM() != null ? req.maxRmseM() : 1.5
                );
                if (reg != null && reg.containsKey("processing_status")) {
                    regResult = reg;
                    payload.put("registration_result", regResult);
                }
            } catch (Exception ex) {
                log.debug("Co-registration skipped or unavailable for runs {} vs {}: {}", histRun.getId(), currRun.getId(), ex.getMessage());
            }
        }

        Map<String, Object> cmp = visionServiceClient.compareDetectree2Temporal(payload);
        Map<String, Object> cov = cmp.get("coverage") instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
        Map<String, Object> regOut = cmp.get("registration") instanceof Map<?, ?> m ? (Map<String, Object>) m : (regResult != null ? regResult : Map.of());
        String cmpStatus = String.valueOf(cmp.getOrDefault("comparison_status", "COMPLETED"));

        TreeComparisonAssessment assessment = comparisonAssessmentRepository.save(TreeComparisonAssessment.builder()
                .organizationId(project.getOrganizationId())
                .projectId(projectId)
                .historicalRunId(histRun.getId())
                .currentRunId(currRun.getId())
                .comparisonStatus(cmpStatus)
                .validCoveragePct(cov.get("valid_coverage_pct") instanceof Number n ? n.doubleValue() : null)
                .validComparisonAreaSqm(cov.get("valid_comparison_area_sqm") instanceof Number n ? n.doubleValue() : null)
                .excludedAreaSqm(cov.get("excluded_area_sqm") instanceof Number n ? n.doubleValue() : null)
                .validComparisonFootprint(parseGeometryMap(cov.get("valid_comparison_footprint_4326")))
                .registrationMethod(regOut.get("registration_method") != null ? String.valueOf(regOut.get("registration_method")) : null)
                .registrationStatus(regOut.get("processing_status") != null ? String.valueOf(regOut.get("processing_status")) : null)
                .controlPointCount(regOut.get("control_point_count") instanceof Number n ? n.intValue() : null)
                .inlierCount(regOut.get("inlier_count") instanceof Number n ? n.intValue() : null)
                .residualErrorM(regOut.get("residual_error_m") instanceof Number n ? n.doubleValue() : null)
                .registrationConfidence(regOut.get("registration_confidence") instanceof Number n ? n.doubleValue() : null)
                .estimatedTransformJson(regOut.isEmpty() ? null : regOut)
                .createdBy(tenantContext.currentUserId())
                .build());
        Map<String, Object> resultOut = new LinkedHashMap<>(cmp);
        resultOut.put("assessment_id", assessment.getId());

        List<Map<String, Object>> matches = cmp.get("matches") instanceof List<?> l ? (List<Map<String, Object>>) l : List.of();
        for (Map<String, Object> m : matches) {
            matchRepository.save(TreeCrownTemporalMatch.builder()
                    .organizationId(project.getOrganizationId())
                    .projectId(projectId)
                    .historicalRunId(histRun.getId())
                    .currentRunId(currRun.getId())
                    .historicalDetectionId(parseUuid(m.get("historical_detection_id")))
                    .currentDetectionId(parseUuid(m.get("current_detection_id")))
                    .matchingScore(m.get("matching_score") instanceof Number n ? n.doubleValue() : null)
                    .centroidDistanceM(m.get("centroid_distance_m") instanceof Number n ? n.doubleValue() : null)
                    .overlapScore(m.get("overlap_score") instanceof Number n ? n.doubleValue() : null)
                    .temporalStatus("PERSISTENT")
                    .build());
        }

        List<Map<String, Object>> anomalies = cmp.get("anomalies") instanceof List<?> l ? (List<Map<String, Object>>) l : List.of();
        for (Map<String, Object> a : anomalies) {
            Geometry ag = null;
            if (a.get("change_geometry") instanceof Map<?, ?> gm) {
                try {
                    ag = GeoJsonUtil.parseMultiPolygon(objectMapper.valueToTree(gm));
                } catch (Exception ignored) {}
            }
            anomalyRepository.save(TreeChangeAnomaly.builder()
                    .organizationId(project.getOrganizationId())
                    .projectId(projectId)
                    .historicalRunId(histRun.getId())
                    .currentRunId(currRun.getId())
                    .anomalyType(String.valueOf(a.getOrDefault("anomaly_type", "POTENTIAL_TREE_LOSS_CLUSTER")))
                    .severity(String.valueOf(a.getOrDefault("severity", "MEDIUM")))
                    .confidence(a.get("confidence") instanceof Number n ? n.doubleValue() : 0.5)
                    .affectedCount(a.get("affected_count") instanceof Number n ? n.intValue() : 0)
                    .changeGeometry(ag)
                    .historicalEvidenceRef(histDs.getId().toString())
                    .currentEvidenceRef(currDs.getId().toString())
                    .verificationStatus("PENDING_REVIEW")
                    .relatedObligationId(req.relatedObligationId())
                    .build());
        }

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "DETECTREE2_TEMPORAL_COMPARED", "TreeDetectionRun", currRun.getId().toString(),
                Map.of("matches", matches.size(), "anomalies", anomalies.size(), "comparison_status", cmpStatus));
        return resultOut;
    }

    @Transactional(readOnly = true)
    public List<TreeComparisonAssessment> listComparisons(UUID projectId) {
        projectService.getProjectEntityAuthorized(projectId);
        return comparisonAssessmentRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
    }

    @Transactional(readOnly = true)
    public List<TreeChangeAnomaly> listAnomalies(UUID projectId) {
        projectService.getProjectEntityAuthorized(projectId);
        return anomalyRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
    }

    @Transactional(readOnly = true)
    public List<TreeCrownTemporalMatch> listMatches(UUID projectId) {
        projectService.getProjectEntityAuthorized(projectId);
        return matchRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
    }

    @Transactional
    public TreeChangeAnomaly reviewAnomaly(UUID projectId, UUID anomalyId, ReviewAnomalyRequest req) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        TreeChangeAnomaly anomaly = anomalyRepository.findById(anomalyId)
                .filter(a -> a.getProjectId().equals(projectId))
                .orElseThrow(() -> new ResourceNotFoundException("Tree change anomaly not found"));

        String next = req.newStatus() != null ? req.newStatus().trim().toUpperCase() : "";
        if (!ALLOWED_REVIEW_STATUSES.contains(next)) {
            throw new BadRequestException("Invalid review status: " + next);
        }

        String prev = anomaly.getVerificationStatus();
        anomaly.setVerificationStatus(next);
        anomaly = anomalyRepository.save(anomaly);

        reviewRepository.save(TreeVerificationReview.builder()
                .organizationId(project.getOrganizationId())
                .projectId(projectId)
                .anomalyId(anomalyId)
                .reviewerId(tenantContext.currentUserId())
                .reviewStatus(next)
                .previousStatus(prev)
                .newStatus(next)
                .comments(req.comments())
                .evidenceReference(req.evidenceReference())
                .build());

        if (Boolean.TRUE.equals(req.requestFieldInspection()) || "FIELD_VERIFICATION_REQUIRED".equals(next)) {
            fieldVerificationService.createInspection(projectId, new CreateInspectionRequest(
                    "Tree Anomaly Field Verification: " + anomaly.getAnomalyType(),
                    "Verify " + anomaly.getAffectedCount() + " crown change candidate(s). Reviewer notes: "
                            + (req.comments() != null ? req.comments() : ""),
                    anomaly.getRelatedObligationId(), null, null, null, null, null,
                    "CRITICAL".equals(anomaly.getSeverity()) || "HIGH".equals(anomaly.getSeverity()) ? "HIGH" : "MEDIUM",
                    anomaly.getSeverity(), null
            ));
        }

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "TREE_ANOMALY_REVIEWED", "TreeChangeAnomaly", anomalyId.toString(),
                Map.of("previous_status", prev, "new_status", next));
        return anomaly;
    }

    @Transactional(readOnly = true)
    public List<TreeVerificationReview> listAnomalyReviews(UUID projectId, UUID anomalyId) {
        projectService.getProjectEntityAuthorized(projectId);
        return reviewRepository.findByAnomalyIdOrderByReviewedAtDesc(anomalyId);
    }

    private List<Map<String, Object>> toCrownPayload(List<TreeCrownDetection> dets) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (TreeCrownDetection d : dets) {
            if (d.getCrownGeometry() == null) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", d.getId().toString());
            m.put("confidence", d.getDetectionConfidence());
            m.put("crown_area_sqm", d.getCrownAreaSqm());
            m.put("crown_geometry", GeoJsonUtil.toGeoJson(d.getCrownGeometry()));
            out.add(m);
        }
        return out;
    }

    private Geometry parseGeometryMap(Object rawMap) {
        if (rawMap instanceof Map<?, ?> gm) {
            try {
                return GeoJsonUtil.parseMultiPolygon(objectMapper.valueToTree(gm));
            } catch (Exception ignored) {}
        }
        return null;
    }

    private UUID parseUuid(Object raw) {
        if (raw == null) return null;
        try {
            return UUID.fromString(String.valueOf(raw));
        } catch (Exception ex) {
            return null;
        }
    }
}
