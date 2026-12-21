package com.ritam.change.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ritam.audit.service.AuditService;
import com.ritam.baseline.entity.SpatialBaseline;
import com.ritam.baseline.entity.SpatialBaselineVersion;
import com.ritam.baseline.repository.SpatialBaselineRepository;
import com.ritam.baseline.repository.SpatialBaselineVersionRepository;
import com.ritam.change.dto.EnvironmentalChangeDtos.*;
import com.ritam.change.entity.*;
import com.ritam.change.repository.*;
import com.ritam.common.exception.BadRequestException;
import com.ritam.common.exception.ResourceNotFoundException;
import com.ritam.common.util.GeoJsonUtil;
import com.ritam.common.util.Sha256Util;
import com.ritam.config.RitamProperties;
import com.ritam.geospatial.entity.ProjectGeometry;
import com.ritam.geospatial.repository.ProjectGeometryRepository;
import com.ritam.integration.ai.QwenIntelligenceClient;
import com.ritam.integration.ai.RasterServiceClient;
import com.ritam.monitoring.entity.ChangeEvent;
import com.ritam.monitoring.repository.ChangeEventRepository;
import com.ritam.project.entity.Project;
import com.ritam.project.service.ProjectService;
import com.ritam.satellite.entity.SatelliteObservation;
import com.ritam.satellite.entity.SatelliteRasterAsset;
import com.ritam.satellite.repository.SatelliteObservationRepository;
import com.ritam.satellite.repository.SatelliteRasterAssetRepository;
import com.ritam.security.TenantContext;
import com.ritam.storage.ObjectStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.locationtech.jts.geom.Geometry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class EnvironmentalChangeService {

    private final ProjectService projectService;
    private final ProjectGeometryRepository projectGeometryRepository;
    private final SpatialBaselineRepository spatialBaselineRepository;
    private final SpatialBaselineVersionRepository spatialBaselineVersionRepository;
    private final SatelliteObservationRepository satelliteObservationRepository;
    private final SatelliteRasterAssetRepository satelliteRasterAssetRepository;
    private final EnvironmentalChangeAssessmentRepository assessmentRepository;
    private final EnvironmentalChangeObservationRepository observationRepository;
    private final EnvironmentalChangeMetricRepository metricRepository;
    private final EnvironmentalChangeZoneRepository zoneRepository;
    private final EnvironmentalChangeRasterAssetRepository rasterAssetRepository;
    private final EnvironmentalChangeComparisonRepository comparisonRepository;
    private final EnvironmentalChangeAiInterpretationRepository aiInterpretationRepository;
    private final EnvironmentalChangeEvidenceRepository evidenceRepository;
    private final EnvironmentalChangeReviewHistoryRepository reviewHistoryRepository;
    private final ChangeEventRepository changeEventRepository;
    private final RasterServiceClient rasterServiceClient;
    private final QwenIntelligenceClient qwenIntelligenceClient;
    private final ObjectStorageService objectStorageService;
    private final RitamProperties properties;
    private final TenantContext tenantContext;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    @Transactional
    public AssessmentSummaryDto createAssessment(UUID projectId, CreateChangeAssessmentRequest req) {
        Project project = projectService.getProjectEntityAuthorized(projectId);

        ProjectGeometry approvedGeo = projectGeometryRepository.findByProjectIdOrderByCreatedAtDesc(projectId)
                .stream()
                .filter(g -> "APPROVED".equalsIgnoreCase(g.getStatus()) && g.getCurrentVersionId() != null)
                .findFirst()
                .orElseThrow(() -> new BadRequestException(
                        "Cannot create environmental change assessment: project has no APPROVED boundary geometry"));

        SpatialBaseline baseline = spatialBaselineRepository.findById(req.baselineId())
                .filter(b -> b.getProjectId().equals(projectId))
                .orElseThrow(() -> new ResourceNotFoundException("Spatial baseline not found for project"));

        if (!"APPROVED".equalsIgnoreCase(baseline.getStatus()) || baseline.getCurrentVersionId() == null) {
            throw new BadRequestException("Spatial baseline must be APPROVED before environmental change detection");
        }

        if (req.periodEnd().isBefore(req.periodStart())) {
            throw new BadRequestException("periodEnd cannot be before periodStart");
        }

        double declineThreshold = req.declineThreshold() != null
                ? req.declineThreshold()
                : properties.getMonitoring().getVegetationLossThreshold();
        double gainThreshold = req.gainThreshold() != null
                ? req.gainThreshold()
                : properties.getMonitoring().getVegetationGainThreshold();

        EnvironmentalChangeAssessment saved = assessmentRepository.save(EnvironmentalChangeAssessment.builder()
                .projectId(projectId)
                .organizationId(project.getOrganizationId())
                .baselineId(baseline.getId())
                .baselineVersionId(baseline.getCurrentVersionId())
                .approvedGeometryId(approvedGeo.getId())
                .approvedGeometryVersionId(approvedGeo.getCurrentVersionId())
                .title(req.title())
                .comparisonMode(req.comparisonMode() != null ? req.comparisonMode() : "BASELINE_VS_CURRENT")
                .periodStart(req.periodStart())
                .periodEnd(req.periodEnd())
                .declineThreshold(declineThreshold)
                .gainThreshold(gainThreshold)
                .status("CREATED")
                .evidenceQuality("INSUFFICIENT_DATA")
                .reviewStatus("PENDING_REVIEW")
                .methodologyNotes(req.methodologyNotes())
                .createdBy(tenantContext.currentUserId())
                .build());

        if (req.observationIds() != null) {
            for (UUID obsId : req.observationIds()) {
                satelliteObservationRepository.findById(obsId)
                        .filter(o -> o.getProjectId().equals(projectId))
                        .ifPresent(obs -> observationRepository.save(EnvironmentalChangeObservation.builder()
                                .assessmentId(saved.getId())
                                .projectId(projectId)
                                .satelliteObservationId(obs.getId())
                                .observationRole("CURRENT")
                                .mission(obs.getMission() != null ? obs.getMission().name() : "SENTINEL_2")
                                .sceneId(obs.getSceneId())
                                .acquisitionDate(obs.getAcquisitionDate())
                                .cloudCoverPct(obs.getCloudCoverPct())
                                .spatialResolutionM(obs.getSpatialResolutionM())
                                .metadataJson(obs.getMetadataJson())
                                .build()));
            }
        }

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "CHANGE_ASSESSMENT_CREATED", "EnvironmentalChangeAssessment", saved.getId().toString(),
                Map.of("project_id", projectId.toString(), "baseline_id", baseline.getId().toString()));

        return toDto(saved);
    }

    @Transactional
    public AssessmentSummaryDto startProcessing(UUID projectId, UUID assessmentId, ProcessChangeAssessmentRequest req) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        EnvironmentalChangeAssessment assessment = getAssessmentAuthorized(projectId, assessmentId);
        SpatialBaselineVersion baselineVersion = spatialBaselineVersionRepository.findById(assessment.getBaselineVersionId())
                .orElseThrow(() -> new ResourceNotFoundException("Approved baseline version not found"));

        assessment.setStatus("PROCESSING");
        assessment.setStartedAt(OffsetDateTime.now());
        assessment.setErrorMessage(null);
        assessmentRepository.save(assessment);

        try {
            EnvironmentalChangeMetric metric;
            String evidenceQuality;

            if (req != null && req.baselineRasterAssetId() != null && req.currentRasterAssetId() != null) {
                metric = processViaRasterService(project, assessment, baselineVersion, req);
                evidenceQuality = classifyEvidenceQuality(metric.getValidCoveragePct(),
                        req.cloudCoverOverridePct() != null ? req.cloudCoverOverridePct() : baselineVersion.getAvgCloudCoverPct(),
                        2);
            } else {
                metric = processFromObservationStats(project, assessment, baselineVersion, req);
                double validPct = req != null && req.validPixelCoverageOverridePct() != null
                        ? req.validPixelCoverageOverridePct()
                        : (baselineVersion.getObservationCount() > 0 ? 85.0 : 0.0);
                double cloudPct = req != null && req.cloudCoverOverridePct() != null
                        ? req.cloudCoverOverridePct()
                        : (baselineVersion.getAvgCloudCoverPct() != null ? baselineVersion.getAvgCloudCoverPct() : 15.0);
                int obsCount = Math.max(1, observationRepository.findByAssessmentIdOrderByAcquisitionDateAsc(assessmentId).size());
                evidenceQuality = (metric.getCurrentNdviMean() == null || validPct < 20.0)
                        ? "INSUFFICIENT_DATA"
                        : classifyEvidenceQuality(validPct, cloudPct, obsCount);
            }

            if (req != null && req.temporalWindows() != null) {
                for (TemporalWindowInput w : req.temporalWindows()) {
                    double delta = (w.ndviMean() != null && metric.getBaselineNdviMean() != null)
                            ? round4(w.ndviMean() - metric.getBaselineNdviMean()) : 0.0;
                    comparisonRepository.save(EnvironmentalChangeComparison.builder()
                            .assessmentId(assessmentId)
                            .projectId(projectId)
                            .periodLabel(w.periodLabel())
                            .windowStart(w.windowStart())
                            .windowEnd(w.windowEnd())
                            .ndviMean(w.ndviMean())
                            .ndviDeltaVsBaseline(delta)
                            .declinePct(delta <= assessment.getDeclineThreshold() ? metric.getDeclinePct() : 0.0)
                            .gainPct(delta >= assessment.getGainThreshold() ? metric.getGainPct() : 0.0)
                            .cloudCoverPct(w.cloudCoverPct())
                            .evidenceQuality(classifyEvidenceQuality(
                                    w.validPixelPct() != null ? w.validPixelPct() : 80.0,
                                    w.cloudCoverPct() != null ? w.cloudCoverPct() : 15.0, 1))
                            .build());
                }
            }

            assessment.setEvidenceQuality(evidenceQuality);
            assessment.setStatus("INSUFFICIENT_DATA".equals(evidenceQuality) ? "INSUFFICIENT_DATA" : "COMPLETED");
            assessment.setCompletedAt(OffsetDateTime.now());
            assessmentRepository.save(assessment);

            // Record monitoring change event if vegetation decline was observed (never labelled illegal deforestation)
            if (metric.getDeclinePct() != null && metric.getDeclinePct() > 0.0 && metric.getNdviDeltaMean() != null) {
                changeEventRepository.save(ChangeEvent.builder()
                        .projectId(projectId)
                        .indicator("NDVI_VEGETATION_CHANGE")
                        .changeType("OBSERVED_VEGETATION_DECLINE")
                        .severity(metric.getDeclinePct() >= 25.0 ? "HIGH" : "MEDIUM")
                        .confidence(metric.getValidCoveragePct() != null ? metric.getValidCoveragePct() / 100.0 : 0.5)
                        .status("POTENTIAL_CHANGE")
                        .baselineDateFrom(assessment.getPeriodStart())
                        .baselineDateTo(assessment.getPeriodEnd())
                        .currentDateFrom(assessment.getPeriodStart())
                        .currentDateTo(assessment.getPeriodEnd())
                        .ndviDelta(metric.getNdviDeltaMean())
                        .evidenceData(Map.of(
                                "assessment_id", assessmentId.toString(),
                                "scientific_note", "NDVI decline reflects vegetation greenness change and requires field verification",
                                "decline_pct", metric.getDeclinePct(),
                                "estimated_decline_area_ha", metric.getEstimatedDeclineAreaHa()
                        ))
                        .build());
            }

            generateAiInterpretationWithFallback(assessment, baselineVersion, metric);

            auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                    "CHANGE_ASSESSMENT_PROCESSED", "EnvironmentalChangeAssessment", assessmentId.toString(),
                    Map.of("status", assessment.getStatus(), "evidence_quality", evidenceQuality));

            return toDto(assessment);
        } catch (Exception ex) {
            assessment.setStatus("FAILED");
            assessment.setErrorMessage(ex.getMessage());
            assessmentRepository.save(assessment);
            throw new BadRequestException("Change detection processing failed: " + ex.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    private EnvironmentalChangeMetric processViaRasterService(
            Project project,
            EnvironmentalChangeAssessment assessment,
            SpatialBaselineVersion baselineVersion,
            ProcessChangeAssessmentRequest req
    ) {
        SatelliteRasterAsset baseAsset = satelliteRasterAssetRepository.findById(req.baselineRasterAssetId())
                .filter(a -> a.getProjectId().equals(project.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Baseline raster asset not found"));
        SatelliteRasterAsset currAsset = satelliteRasterAssetRepository.findById(req.currentRasterAssetId())
                .filter(a -> a.getProjectId().equals(project.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Current raster asset not found"));

        byte[] baseBytes;
        byte[] currBytes;
        try (var bIn = objectStorageService.download(baseAsset.getObjectKey());
             var cIn = objectStorageService.download(currAsset.getObjectKey())) {
            baseBytes = bIn.readAllBytes();
            currBytes = cIn.readAllBytes();
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Failed to read raster assets from storage", e);
        }

        Map<String, Object> boundaryGeoJson = null;
        ProjectGeometry geo = projectGeometryRepository.findById(assessment.getApprovedGeometryId()).orElse(null);
        if (geo != null && geo.getApprovedGeometry() != null) {
            JsonNode node = GeoJsonUtil.toGeoJson(geo.getApprovedGeometry());
            boundaryGeoJson = objectMapper.convertValue(node, Map.class);
        }

        Map<String, Object> res = rasterServiceClient.processChangeDetection(
                baseBytes, currBytes,
                assessment.getDeclineThreshold(), assessment.getGainThreshold(), boundaryGeoJson);

        // Save change-detection GeoTIFF output into local storage
        String b64 = (String) res.get("output_change_geotiff_b64");
        if (b64 != null && !b64.isBlank()) {
            byte[] outTiff = Base64.getDecoder().decode(b64);
            String objectKey = String.format("tenants/%s/projects/%s/change-detection/%s/ndvi_delta.tif",
                    project.getOrganizationId(), project.getId(), assessment.getId());
            String storageUrl = objectStorageService.upload(objectKey, outTiff, "image/tiff");
            rasterAssetRepository.save(EnvironmentalChangeRasterAsset.builder()
                    .assessmentId(assessment.getId())
                    .projectId(project.getId())
                    .organizationId(project.getOrganizationId())
                    .assetType("NDVI_DELTA_GEOTIFF")
                    .objectKey(objectKey)
                    .storageUrl(storageUrl)
                    .fileHashSha256(Sha256Util.sha256Hex(outTiff))
                    .fileSizeBytes((long) outTiff.length)
                    .crs((String) res.getOrDefault("crs", "EPSG:4326"))
                    .processingParamsJson(Map.of(
                            "decline_threshold", assessment.getDeclineThreshold(),
                            "gain_threshold", assessment.getGainThreshold(),
                            "baseline_asset_id", baseAsset.getId().toString(),
                            "current_asset_id", currAsset.getId().toString()
                    ))
                    .build());
        }

        // Persist change-zone polygons
        List<Map<String, Object>> zones = (List<Map<String, Object>>) res.get("change_zones");
        if (zones != null) {
            for (Map<String, Object> z : zones) {
                Geometry geom = null;
                try {
                    if (z.get("geometry") != null) {
                        JsonNode gNode = objectMapper.valueToTree(z.get("geometry"));
                        geom = GeoJsonUtil.parseMultiPolygon(gNode);
                    }
                } catch (Exception ignored) {
                    // Skip non-polygon fragments gracefully
                }
                zoneRepository.save(EnvironmentalChangeZone.builder()
                        .assessmentId(assessment.getId())
                        .projectId(project.getId())
                        .organizationId(project.getOrganizationId())
                        .zoneType(String.valueOf(z.getOrDefault("zone_type", "OBSERVED_VEGETATION_DECLINE")))
                        .scientificClassification(String.valueOf(z.getOrDefault("zone_type", "OBSERVED_VEGETATION_DECLINE")))
                        .severity(String.valueOf(z.getOrDefault("severity", "MODERATE")))
                        .meanNdviDelta(toDouble(z.get("mean_ndvi_delta")))
                        .estimatedAreaHa(toDouble(z.get("estimated_area_ha")))
                        .isPersistent(false)
                        .geometry(geom)
                        .build());
            }
        }

        return metricRepository.save(EnvironmentalChangeMetric.builder()
                .assessmentId(assessment.getId())
                .projectId(project.getId())
                .baselineNdviMean(toDouble(res.get("baseline_ndvi_mean")))
                .baselineNdviMedian(toDouble(res.get("baseline_ndvi_median")))
                .baselineNdviMin(toDouble(res.get("baseline_ndvi_min")))
                .baselineNdviMax(toDouble(res.get("baseline_ndvi_max")))
                .baselineNdviStd(toDouble(res.get("baseline_ndvi_std")))
                .currentNdviMean(toDouble(res.get("current_ndvi_mean")))
                .currentNdviMedian(toDouble(res.get("current_ndvi_median")))
                .currentNdviMin(toDouble(res.get("current_ndvi_min")))
                .currentNdviMax(toDouble(res.get("current_ndvi_max")))
                .currentNdviStd(toDouble(res.get("current_ndvi_std")))
                .ndviDeltaMean(toDouble(res.get("ndvi_delta_mean")))
                .ndviDeltaMedian(toDouble(res.get("ndvi_delta_median")))
                .validPixelCount(toInt(res.get("valid_pixel_count")))
                .totalPixelCount(toInt(res.get("total_pixel_count")))
                .validCoveragePct(toDouble(res.get("valid_coverage_pct")))
                .declinePct(toDouble(res.get("decline_pct")))
                .gainPct(toDouble(res.get("gain_pct")))
                .stablePct(toDouble(res.get("stable_pct")))
                .estimatedDeclineAreaHa(toDouble(res.get("estimated_decline_area_ha")))
                .estimatedGainAreaHa(toDouble(res.get("estimated_gain_area_ha")))
                .estimatedStableAreaHa(toDouble(res.get("estimated_stable_area_ha")))
                .waterMetricsJson((Map<String, Object>) res.get("water_metrics"))
                .formula(String.valueOf(res.getOrDefault("formula", "NDVI = (NIR - RED) / (NIR + RED)")))
                .build());
    }

    private EnvironmentalChangeMetric processFromObservationStats(
            Project project,
            EnvironmentalChangeAssessment assessment,
            SpatialBaselineVersion baselineVersion,
            ProcessChangeAssessmentRequest req
    ) {
        Double baseNdvi = req != null && req.baselineNdviOverride() != null
                ? req.baselineNdviOverride()
                : baselineVersion.getNdviMean();
        Double currNdvi = req != null ? req.currentNdviOverride() : null;

        if (baseNdvi == null || currNdvi == null) {
            return metricRepository.save(EnvironmentalChangeMetric.builder()
                    .assessmentId(assessment.getId())
                    .projectId(project.getId())
                    .baselineNdviMean(baseNdvi)
                    .currentNdviMean(currNdvi)
                    .validPixelCount(0)
                    .totalPixelCount(0)
                    .validCoveragePct(0.0)
                    .formula("NDVI = (NIR - RED) / (NIR + RED)")
                    .build());
        }

        double delta = round4(currNdvi - baseNdvi);
        double areaHa = project.getAreaHectares() != null ? project.getAreaHectares() : 100.0;
        double declinePct = delta <= assessment.getDeclineThreshold() ? Math.min(100.0, Math.abs(delta) * 100.0) : 0.0;
        double gainPct = delta >= assessment.getGainThreshold() ? Math.min(100.0, Math.abs(delta) * 100.0) : 0.0;
        double stablePct = Math.max(0.0, round4(100.0 - declinePct - gainPct));

        if (declinePct > 0.0) {
            ProjectGeometry geo = projectGeometryRepository.findById(assessment.getApprovedGeometryId()).orElse(null);
            zoneRepository.save(EnvironmentalChangeZone.builder()
                    .assessmentId(assessment.getId())
                    .projectId(project.getId())
                    .organizationId(project.getOrganizationId())
                    .zoneType("OBSERVED_VEGETATION_DECLINE")
                    .scientificClassification("OBSERVED_VEGETATION_DECLINE")
                    .severity(delta <= -0.30 ? "HIGH" : "MODERATE")
                    .meanNdviDelta(delta)
                    .estimatedAreaHa(round4(areaHa * declinePct / 100.0))
                    .isPersistent(false)
                    .geometry(geo != null ? geo.getApprovedGeometry() : null)
                    .build());
        }

        double validCov = req.validPixelCoverageOverridePct() != null ? req.validPixelCoverageOverridePct() : 85.0;
        return metricRepository.save(EnvironmentalChangeMetric.builder()
                .assessmentId(assessment.getId())
                .projectId(project.getId())
                .baselineNdviMean(baseNdvi)
                .baselineNdviMedian(baseNdvi)
                .baselineNdviMin(baselineVersion.getNdviMin())
                .baselineNdviMax(baselineVersion.getNdviMax())
                .currentNdviMean(currNdvi)
                .currentNdviMedian(currNdvi)
                .ndviDeltaMean(delta)
                .ndviDeltaMedian(delta)
                .validPixelCount(100)
                .totalPixelCount(100)
                .validCoveragePct(validCov)
                .declinePct(round4(declinePct))
                .gainPct(round4(gainPct))
                .stablePct(stablePct)
                .estimatedDeclineAreaHa(round4(areaHa * declinePct / 100.0))
                .estimatedGainAreaHa(round4(areaHa * gainPct / 100.0))
                .estimatedStableAreaHa(round4(areaHa * stablePct / 100.0))
                .formula("NDVI = (NIR - RED) / (NIR + RED); Delta = NDVI_current - NDVI_baseline")
                .build());
    }

    @SuppressWarnings("unchecked")
    private void generateAiInterpretationWithFallback(
            EnvironmentalChangeAssessment assessment,
            SpatialBaselineVersion baselineVersion,
            EnvironmentalChangeMetric metric
    ) {
        long t0 = System.currentTimeMillis();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("assessment_id", assessment.getId().toString());
        payload.put("project_id", assessment.getProjectId().toString());
        payload.put("period_start", assessment.getPeriodStart().toString());
        payload.put("period_end", assessment.getPeriodEnd().toString());
        payload.put("baseline_ndvi_mean", baselineVersion.getNdviMean());
        payload.put("current_ndvi_mean", metric.getCurrentNdviMean());
        payload.put("ndvi_delta_mean", metric.getNdviDeltaMean());
        payload.put("decline_pct", metric.getDeclinePct());
        payload.put("gain_pct", metric.getGainPct());
        payload.put("estimated_decline_area_ha", metric.getEstimatedDeclineAreaHa());
        payload.put("evidence_quality", assessment.getEvidenceQuality());

        try {
            Map<String, Object> aiResp = qwenIntelligenceClient.interpretChange(payload);
            long elapsed = System.currentTimeMillis() - t0;
            aiInterpretationRepository.save(EnvironmentalChangeAiInterpretation.builder()
                    .assessmentId(assessment.getId())
                    .projectId(assessment.getProjectId())
                    .modelId("Qwen/Qwen3-VL-2B-Instruct")
                    .promptVersion("phase5-v1")
                    .aiStatus("QWEN_VERIFIED")
                    .summary(String.valueOf(aiResp.getOrDefault("summary", "")))
                    .vegetationDeclineExplanation(String.valueOf(aiResp.getOrDefault("vegetationDeclineExplanation", "")))
                    .implications(String.valueOf(aiResp.getOrDefault("implications", "")))
                    .structuredOutputJson(aiResp)
                    .evidenceGapsJson((List<String>) aiResp.getOrDefault("evidenceGaps", List.of()))
                    .recommendedChecksJson((List<String>) aiResp.getOrDefault("recommendedFieldChecks", List.of()))
                    .generationMs(elapsed)
                    .build());
        } catch (Exception ex) {
            long elapsed = System.currentTimeMillis() - t0;
            String summary = metric.getNdviDeltaMean() == null
                    ? "Insufficient satellite observation data to compute environmental change."
                    : String.format("Observed mean NDVI delta of %.4f (%.2f%% decline area, %.2f%% gain area). Evidence quality: %s. Field verification is required before attributing cause.",
                    metric.getNdviDeltaMean(), metric.getDeclinePct(), metric.getGainPct(), assessment.getEvidenceQuality());
            List<String> gaps = new ArrayList<>();
            if ("INSUFFICIENT_DATA".equals(assessment.getEvidenceQuality()) || "LOW".equals(assessment.getEvidenceQuality())) {
                gaps.add("Higher-quality cloud-free Sentinel-2 observations are required.");
            }
            gaps.add("On-ground field verification is required to confirm cause of any NDVI change.");

            aiInterpretationRepository.save(EnvironmentalChangeAiInterpretation.builder()
                    .assessmentId(assessment.getId())
                    .projectId(assessment.getProjectId())
                    .modelId("Qwen/Qwen3-VL-2B-Instruct")
                    .promptVersion("phase5-v1")
                    .aiStatus("FALLBACK_DETERMINISTIC")
                    .summary(summary)
                    .vegetationDeclineExplanation("Deterministic fallback generated because Qwen inference service was unavailable.")
                    .implications("NDVI change alone does not prove illegal deforestation or legal non-compliance.")
                    .structuredOutputJson(Map.of("summary", summary, "requiresHumanReview", true))
                    .evidenceGapsJson(gaps)
                    .recommendedChecksJson(List.of("Conduct field inspection in observed vegetation decline zones."))
                    .generationMs(elapsed)
                    .build());
        }
    }

    public static String classifyEvidenceQuality(double validCoveragePct, Double cloudCoverPct, int observationCount) {
        if (observationCount <= 0 || validCoveragePct < 20.0) return "INSUFFICIENT_DATA";
        double cloud = cloudCoverPct != null ? cloudCoverPct : 25.0;
        if (validCoveragePct >= 80.0 && cloud <= 20.0) return "HIGH";
        if (validCoveragePct >= 50.0 && cloud <= 40.0) return "MEDIUM";
        return "LOW";
    }

    @Transactional(readOnly = true)
    public List<AssessmentSummaryDto> listAssessments(UUID projectId) {
        projectService.getProjectEntityAuthorized(projectId);
        return assessmentRepository.findByProjectIdOrderByCreatedAtDesc(projectId).stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public AssessmentSummaryDto getAssessment(UUID projectId, UUID assessmentId) {
        projectService.getProjectEntityAuthorized(projectId);
        return toDto(getAssessmentAuthorized(projectId, assessmentId));
    }

    @Transactional(readOnly = true)
    public ChangeMetricsDto getMetrics(UUID projectId, UUID assessmentId) {
        projectService.getProjectEntityAuthorized(projectId);
        getAssessmentAuthorized(projectId, assessmentId);
        EnvironmentalChangeMetric m = metricRepository.findByAssessmentId(assessmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Change metrics not yet computed for assessment"));
        return new ChangeMetricsDto(
                m.getId(), m.getAssessmentId(),
                m.getBaselineNdviMean(), m.getBaselineNdviMedian(), m.getBaselineNdviMin(), m.getBaselineNdviMax(), m.getBaselineNdviStd(),
                m.getCurrentNdviMean(), m.getCurrentNdviMedian(), m.getCurrentNdviMin(), m.getCurrentNdviMax(), m.getCurrentNdviStd(),
                m.getNdviDeltaMean(), m.getNdviDeltaMedian(),
                m.getValidPixelCount(), m.getTotalPixelCount(), m.getValidCoveragePct(),
                m.getDeclinePct(), m.getGainPct(), m.getStablePct(),
                m.getEstimatedDeclineAreaHa(), m.getEstimatedGainAreaHa(), m.getEstimatedStableAreaHa(),
                m.getWaterMetricsJson(), m.getLandCoverTransitionsJson(), m.getSarIndicatorsJson(),
                m.getFormula(), m.getProcessingVersion()
        );
    }

    @Transactional(readOnly = true)
    public List<ChangeZoneDto> getZones(UUID projectId, UUID assessmentId) {
        projectService.getProjectEntityAuthorized(projectId);
        getAssessmentAuthorized(projectId, assessmentId);
        return zoneRepository.findByAssessmentIdOrderByEstimatedAreaHaDesc(assessmentId).stream()
                .map(z -> new ChangeZoneDto(
                        z.getId(), z.getZoneType(), z.getScientificClassification(),
                        z.getSeverity(), z.getMeanNdviDelta(), z.getEstimatedAreaHa(),
                        z.getIsPersistent(),
                        z.getGeometry() != null ? objectMapper.convertValue(GeoJsonUtil.toGeoJson(z.getGeometry()), Map.class) : null
                )).toList();
    }

    @Transactional(readOnly = true)
    public List<EnvironmentalChangeComparison> getComparisons(UUID projectId, UUID assessmentId) {
        projectService.getProjectEntityAuthorized(projectId);
        getAssessmentAuthorized(projectId, assessmentId);
        return comparisonRepository.findByAssessmentIdOrderByWindowStartAsc(assessmentId);
    }

    @Transactional(readOnly = true)
    public List<EnvironmentalChangeObservation> getObservations(UUID projectId, UUID assessmentId) {
        projectService.getProjectEntityAuthorized(projectId);
        getAssessmentAuthorized(projectId, assessmentId);
        return observationRepository.findByAssessmentIdOrderByAcquisitionDateAsc(assessmentId);
    }

    @Transactional(readOnly = true)
    public List<EnvironmentalChangeRasterAsset> getRasterAssets(UUID projectId, UUID assessmentId) {
        projectService.getProjectEntityAuthorized(projectId);
        getAssessmentAuthorized(projectId, assessmentId);
        return rasterAssetRepository.findByAssessmentIdOrderByCreatedAtDesc(assessmentId);
    }

    @Transactional(readOnly = true)
    public EnvironmentalChangeAiInterpretation getAiInterpretation(UUID projectId, UUID assessmentId) {
        projectService.getProjectEntityAuthorized(projectId);
        getAssessmentAuthorized(projectId, assessmentId);
        return aiInterpretationRepository.findFirstByAssessmentIdOrderByCreatedAtDesc(assessmentId)
                .orElseThrow(() -> new ResourceNotFoundException("AI interpretation not available for assessment"));
    }

    @Transactional
    public AssessmentSummaryDto submitForReview(UUID projectId, UUID assessmentId, ReviewDecisionRequest req) {
        return transitionReview(projectId, assessmentId, "SUBMIT_FOR_REVIEW", "SUBMITTED_FOR_REVIEW", req);
    }

    @Transactional
    public AssessmentSummaryDto approve(UUID projectId, UUID assessmentId, ReviewDecisionRequest req) {
        return transitionReview(projectId, assessmentId, "APPROVE", "APPROVED", req);
    }

    @Transactional
    public AssessmentSummaryDto reject(UUID projectId, UUID assessmentId, ReviewDecisionRequest req) {
        return transitionReview(projectId, assessmentId, "REJECT", "REJECTED", req);
    }

    @Transactional(readOnly = true)
    public List<EnvironmentalChangeReviewHistory> getReviewHistory(UUID projectId, UUID assessmentId) {
        projectService.getProjectEntityAuthorized(projectId);
        getAssessmentAuthorized(projectId, assessmentId);
        return reviewHistoryRepository.findByAssessmentIdOrderByCreatedAtDesc(assessmentId);
    }

    @Transactional(readOnly = true)
    public ChangeOverviewDto getOverview() {
        List<EnvironmentalChangeAssessment> all = tenantContext.isElevatedAuthority()
                ? assessmentRepository.findAll()
                : assessmentRepository.findByOrganizationIdOrderByCreatedAtDesc(tenantContext.currentOrganizationId());
        long monitoredProjects = all.stream().map(EnvironmentalChangeAssessment::getProjectId).distinct().count();
        long completed = all.stream().filter(a -> "COMPLETED".equals(a.getStatus())).count();
        long pendingReviews = all.stream().filter(a -> "SUBMITTED_FOR_REVIEW".equals(a.getReviewStatus()) || "PENDING_REVIEW".equals(a.getReviewStatus())).count();
        double declineArea = 0.0;
        long declineCount = 0;
        for (EnvironmentalChangeAssessment a : all) {
            Optional<EnvironmentalChangeMetric> m = metricRepository.findByAssessmentId(a.getId());
            if (m.isPresent() && m.get().getDeclinePct() != null && m.get().getDeclinePct() > 0.0) {
                declineCount++;
                declineArea += m.get().getEstimatedDeclineAreaHa() != null ? m.get().getEstimatedDeclineAreaHa() : 0.0;
            }
        }
        return new ChangeOverviewDto(monitoredProjects, completed, declineCount, round4(declineArea), pendingReviews);
    }

    private AssessmentSummaryDto transitionReview(
            UUID projectId, UUID assessmentId, String action, String newStatus, ReviewDecisionRequest req) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        EnvironmentalChangeAssessment assessment = getAssessmentAuthorized(projectId, assessmentId);
        String prev = assessment.getReviewStatus();
        assessment.setReviewStatus(newStatus);
        assessment.setReviewedBy(tenantContext.currentUserId());
        assessment.setReviewedAt(OffsetDateTime.now());
        assessmentRepository.save(assessment);

        reviewHistoryRepository.save(EnvironmentalChangeReviewHistory.builder()
                .assessmentId(assessmentId)
                .projectId(projectId)
                .organizationId(project.getOrganizationId())
                .action(action)
                .previousStatus(prev)
                .newStatus(newStatus)
                .reviewerId(tenantContext.currentUserId())
                .comments(req != null ? req.comments() : null)
                .build());

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "CHANGE_ASSESSMENT_" + action, "EnvironmentalChangeAssessment", assessmentId.toString(),
                Map.of("previous_status", prev, "new_status", newStatus));
        return toDto(assessment);
    }

    private EnvironmentalChangeAssessment getAssessmentAuthorized(UUID projectId, UUID assessmentId) {
        return assessmentRepository.findById(assessmentId)
                .filter(a -> a.getProjectId().equals(projectId))
                .orElseThrow(() -> new ResourceNotFoundException("Environmental change assessment not found"));
    }

    private AssessmentSummaryDto toDto(EnvironmentalChangeAssessment a) {
        return new AssessmentSummaryDto(
                a.getId(), a.getProjectId(), a.getBaselineId(), a.getBaselineVersionId(),
                a.getApprovedGeometryId(), a.getApprovedGeometryVersionId(),
                a.getTitle(), a.getComparisonMode(), a.getPeriodStart(), a.getPeriodEnd(),
                a.getDeclineThreshold(), a.getGainThreshold(), a.getStatus(),
                a.getEvidenceQuality(), a.getReviewStatus(), a.getMethodologyNotes(),
                a.getErrorMessage(), a.getStartedAt(), a.getCompletedAt(), a.getCreatedAt()
        );
    }

    private static double round4(double v) {
        return Math.round(v * 10000.0) / 10000.0;
    }

    private static Double toDouble(Object v) {
        return v instanceof Number n ? n.doubleValue() : null;
    }

    private static Integer toInt(Object v) {
        return v instanceof Number n ? n.intValue() : 0;
    }
}
