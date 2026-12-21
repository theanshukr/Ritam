package com.ritam.baseline.service;

import com.ritam.audit.service.AuditService;
import com.ritam.baseline.dto.SpatialBaselineDtos.*;
import com.ritam.baseline.entity.SpatialBaseline;
import com.ritam.baseline.entity.SpatialBaselineApproval;
import com.ritam.baseline.entity.SpatialBaselineVersion;
import com.ritam.baseline.repository.SpatialBaselineApprovalRepository;
import com.ritam.baseline.repository.SpatialBaselineRepository;
import com.ritam.baseline.repository.SpatialBaselineVersionRepository;
import com.ritam.common.exception.BadRequestException;
import com.ritam.common.exception.ResourceNotFoundException;
import com.ritam.common.util.GeoJsonUtil;
import com.ritam.geospatial.entity.ProjectGeometry;
import com.ritam.geospatial.repository.ProjectGeometryRepository;
import com.ritam.integration.copernicus.CopernicusClient;
import com.ritam.integration.copernicus.CopernicusClient.NdviStats;
import com.ritam.project.entity.Project;
import com.ritam.project.service.ProjectService;
import com.ritam.satellite.entity.SatelliteMission;
import com.ritam.satellite.entity.SatelliteObservation;
import com.ritam.satellite.entity.SatelliteRasterAsset;
import com.ritam.satellite.repository.SatelliteObservationRepository;
import com.ritam.satellite.repository.SatelliteRasterAssetRepository;
import com.ritam.satellite.service.SatelliteIntelligenceService;
import com.ritam.security.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class SpatialBaselineService {

    private final SpatialBaselineRepository baselineRepository;
    private final SpatialBaselineVersionRepository versionRepository;
    private final SpatialBaselineApprovalRepository approvalRepository;
    private final ProjectService projectService;
    private final ProjectGeometryRepository projectGeometryRepository;
    private final SatelliteObservationRepository observationRepository;
    private final SatelliteRasterAssetRepository assetRepository;
    private final SatelliteIntelligenceService satelliteService;
    private final CopernicusClient copernicusClient;
    private final TenantContext tenantContext;
    private final AuditService auditService;

    @Transactional
    public Map<String, Object> createBaseline(UUID projectId, CreateSpatialBaselineRequest req) {
        Project project = projectService.getProjectEntityAuthorized(projectId);

        // Enforce Phase 2 approved geometry gate
        ProjectGeometry pg = projectGeometryRepository.findTopByProjectIdOrderByCreatedAtDesc(projectId).orElse(null);
        if (pg == null || !"APPROVED".equalsIgnoreCase(pg.getStatus())) {
            throw new BadRequestException("Project boundary must be approved before generating an official spatial baseline (current status: " + (pg != null ? pg.getStatus() : "MISSING") + ").");
        }
        if (project.getBoundary() == null || project.getBoundary().isEmpty()) {
            throw new BadRequestException("Project has no approved boundary geometry.");
        }
        if (req.baselinePeriodEnd().isBefore(req.baselinePeriodStart())) {
            throw new BadRequestException("baseline_period_end must be after baseline_period_start.");
        }
        if (req.projectCommencementDate() != null && req.baselinePeriodEnd().isAfter(req.projectCommencementDate())) {
            throw new BadRequestException("baseline_period_end must be on or before project_commencement_date.");
        }

        double maxCloud = req.maxCloudCover() != null ? req.maxCloudCover() : 20.0;
        if (Boolean.TRUE.equals(req.autoDiscover())) {
            try {
                satelliteService.searchAndCatalog(projectId, SatelliteMission.SENTINEL_2,
                        req.baselinePeriodStart(), req.baselinePeriodEnd(), maxCloud);
            } catch (Exception ex) {
                log.warn("Auto-discovery failed during baseline creation for project {}: {}", projectId, ex.getMessage());
            }
        }

        List<SatelliteObservation> suitable = observationRepository.findByProjectIdOrderByAcquisitionDateDesc(projectId).stream()
                .filter(o -> o.getAcquisitionDate() != null)
                .filter(o -> !o.getAcquisitionDate().toLocalDate().isBefore(req.baselinePeriodStart())
                        && !o.getAcquisitionDate().toLocalDate().isAfter(req.baselinePeriodEnd()))
                .filter(o -> o.getCloudCoverPct() == null || o.getCloudCoverPct() <= maxCloud)
                .toList();

        SpatialBaseline baseline = baselineRepository.save(SpatialBaseline.builder()
                .projectId(projectId)
                .organizationId(project.getOrganizationId())
                .approvedGeometryId(pg != null ? pg.getId() : null)
                .approvedGeometryVersionId(pg != null ? pg.getCurrentVersionId() : null)
                .baselinePeriodStart(req.baselinePeriodStart())
                .baselinePeriodEnd(req.baselinePeriodEnd())
                .ecApprovalDate(req.ecApprovalDate())
                .projectCommencementDate(req.projectCommencementDate())
                .status("DRAFT")
                .qualityFlag("SUFFICIENT")
                .createdBy(tenantContext.currentUserId())
                .build());

        NdviStats ndviStats = null;
        String qualityNotes;
        String qualityFlag;
        String baselineStatus;

        if (suitable.isEmpty()) {
            qualityFlag = "INSUFFICIENT_IMAGERY";
            baselineStatus = "INCOMPLETE";
            qualityNotes = "No suitable low-cloud satellite observations (<= " + maxCloud + "%) found in ["
                    + req.baselinePeriodStart() + " .. " + req.baselinePeriodEnd() + "].";
        } else {
            // Try processed raster assets first, then live Copernicus NDVI stats
            List<SatelliteRasterAsset> assets = assetRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
            Optional<SatelliteRasterAsset> ndviAsset = assets.stream()
                    .filter(a -> "NDVI_RASTER".equals(a.getAssetType()) && a.getStatisticsJson() != null)
                    .findFirst();

            if (ndviAsset.isPresent()) {
                Map<String, Object> st = ndviAsset.get().getStatisticsJson();
                ndviStats = new NdviStats(
                        toDouble(st.get("ndvi_mean")),
                        toDouble(st.get("ndvi_min")),
                        toDouble(st.get("ndvi_max")),
                        suitable.size()
                );
                qualityFlag = "SUFFICIENT";
                baselineStatus = "REVIEW_PENDING";
                qualityNotes = "Derived from " + suitable.size() + " cataloged observation(s) and stored raster asset.";
            } else {
                try {
                    double[] bbox = GeoJsonUtil.extractBoundingBox(project.getBoundary());
                    ndviStats = copernicusClient.computeNdviStats(bbox, req.baselinePeriodStart(), req.baselinePeriodEnd(), maxCloud);
                    qualityFlag = "SUFFICIENT";
                    baselineStatus = "REVIEW_PENDING";
                    qualityNotes = "Computed via Copernicus Sentinel-2 L2A Statistical API across " + suitable.size() + " scene(s).";
                } catch (Exception ex) {
                    qualityFlag = "INSUFFICIENT_IMAGERY";
                    baselineStatus = "INCOMPLETE";
                    qualityNotes = "Scenes discovered (" + suitable.size() + "), but NDVI statistics unavailable: " + ex.getMessage();
                }
            }
        }

        Double avgCloud = suitable.isEmpty() ? null : suitable.stream()
                .filter(o -> o.getCloudCoverPct() != null)
                .mapToDouble(SatelliteObservation::getCloudCoverPct)
                .average().orElse(0.0);

        Map<String, Object> density = ndviStats != null ? estimateDensityFromNdvi(ndviStats.ndviMean()) : Map.of();
        Map<String, Object> landCover = ndviStats != null ? Map.of(
                "estimation_basis", "Sentinel-2 10m spectral NDVI classes (area-level estimate, not tree count)",
                "vegetation_cover_pct", density.getOrDefault("vegetated_pct", 0.0),
                "barren_or_builtup_pct", density.getOrDefault("non_vegetated_pct", 0.0)
        ) : Map.of();

        SpatialBaselineVersion version = versionRepository.save(SpatialBaselineVersion.builder()
                .spatialBaselineId(baseline.getId())
                .projectId(projectId)
                .versionNumber(1)
                .observationCount(suitable.size())
                .avgCloudCoverPct(avgCloud)
                .spatialResolutionM(10.0)
                .crs("EPSG:4326")
                .ndviMean(ndviStats != null ? ndviStats.ndviMean() : null)
                .ndviMin(ndviStats != null ? ndviStats.ndviMin() : null)
                .ndviMax(ndviStats != null ? ndviStats.ndviMax() : null)
                .vegetationCoveragePct(ndviStats != null ? toDouble(density.get("vegetated_pct")) : null)
                .vegetationDensityJson(density)
                .landCoverJson(landCover)
                .waterCoveragePct(ndviStats != null && ndviStats.ndviMin() < 0.0 ? 2.0 : 0.0)
                .formulasJson(Map.of(
                        "ndvi", "(B08 - B04) / (B08 + B04)",
                        "scientific_caveat", "Sentinel-2 10m resolution indicates spectral greenness, not individual tree counts or survival proof."
                ))
                .processingParamsJson(Map.of("max_cloud_cover_pct", maxCloud, "mission", "SENTINEL_2"))
                .sourceObservationIdsJson(suitable.stream().map(o -> o.getId().toString()).toList())
                .qualityNotes(qualityNotes)
                .createdBy(tenantContext.currentUserId())
                .build());

        baseline.setCurrentVersionId(version.getId());
        baseline.setStatus(baselineStatus);
        baseline.setQualityFlag(qualityFlag);
        baseline = baselineRepository.save(baseline);

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "SPATIAL_BASELINE_CREATED", "SpatialBaseline", baseline.getId().toString(),
                Map.of("status", baselineStatus, "quality_flag", qualityFlag, "observations", suitable.size()));

        return Map.of("baseline", baseline, "version", version);
    }

    @Transactional(readOnly = true)
    public List<SpatialBaseline> listBaselines(UUID projectId) {
        projectService.getProjectEntityAuthorized(projectId);
        return baselineRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getBaselineDetail(UUID projectId, UUID baselineId) {
        projectService.getProjectEntityAuthorized(projectId);
        SpatialBaseline baseline = getBaselineAuthorized(projectId, baselineId);
        SpatialBaselineVersion version = versionRepository.findTopBySpatialBaselineIdOrderByVersionNumberDesc(baselineId).orElse(null);
        List<SpatialBaselineApproval> approvals = approvalRepository.findBySpatialBaselineIdOrderByCreatedAtDesc(baselineId);
        return Map.of("baseline", baseline, "current_version", version != null ? version : Map.of(), "approvals", approvals);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getBaselineHistory(UUID projectId, UUID baselineId) {
        projectService.getProjectEntityAuthorized(projectId);
        getBaselineAuthorized(projectId, baselineId);
        List<SpatialBaselineVersion> versions = versionRepository.findBySpatialBaselineIdOrderByVersionNumberDesc(baselineId);
        List<SpatialBaselineApproval> approvals = approvalRepository.findBySpatialBaselineIdOrderByCreatedAtDesc(baselineId);
        return Map.of("versions", versions, "approvals", approvals);
    }

    @Transactional
    public SpatialBaseline submitForReview(UUID projectId, UUID baselineId, BaselineReviewRequest req) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        SpatialBaseline baseline = getBaselineAuthorized(projectId, baselineId);
        if ("APPROVED".equalsIgnoreCase(baseline.getStatus())) {
            throw new BadRequestException("Baseline is already APPROVED and cannot be resubmitted; create a new baseline version instead.");
        }
        if ("INCOMPLETE".equalsIgnoreCase(baseline.getStatus())) {
            throw new BadRequestException("Cannot submit an incomplete baseline with insufficient imagery for approval.");
        }
        baseline.setStatus("REVIEW_PENDING");
        baseline = baselineRepository.save(baseline);

        approvalRepository.save(SpatialBaselineApproval.builder()
                .spatialBaselineId(baselineId)
                .versionId(baseline.getCurrentVersionId())
                .projectId(projectId)
                .organizationId(project.getOrganizationId())
                .decision("SUBMITTED")
                .reviewerId(tenantContext.currentUserId())
                .reviewedAt(OffsetDateTime.now())
                .notes(req != null ? req.notes() : "Submitted for baseline approval")
                .build());
        return baseline;
    }

    @Transactional
    public SpatialBaseline approveBaseline(UUID projectId, UUID baselineId, BaselineReviewRequest req) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        SpatialBaseline baseline = getBaselineAuthorized(projectId, baselineId);
        if ("APPROVED".equalsIgnoreCase(baseline.getStatus())) {
            throw new BadRequestException("Baseline is already APPROVED and immutable; create a new baseline version instead.");
        }
        if ("INCOMPLETE".equalsIgnoreCase(baseline.getStatus())) {
            throw new BadRequestException("Cannot approve an incomplete baseline with insufficient imagery.");
        }
        baseline.setStatus("APPROVED");
        baseline = baselineRepository.save(baseline);

        approvalRepository.save(SpatialBaselineApproval.builder()
                .spatialBaselineId(baselineId)
                .versionId(baseline.getCurrentVersionId())
                .projectId(projectId)
                .organizationId(project.getOrganizationId())
                .decision("APPROVED")
                .reviewerId(tenantContext.currentUserId())
                .reviewedAt(OffsetDateTime.now())
                .notes(req != null ? req.notes() : "Approved authoritative spatial baseline")
                .build());

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "SPATIAL_BASELINE_APPROVED", "SpatialBaseline", baselineId.toString(),
                Map.of("version_id", String.valueOf(baseline.getCurrentVersionId())));
        return baseline;
    }

    @Transactional
    public SpatialBaseline rejectBaseline(UUID projectId, UUID baselineId, BaselineReviewRequest req) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        SpatialBaseline baseline = getBaselineAuthorized(projectId, baselineId);
        baseline.setStatus("REJECTED");
        baseline = baselineRepository.save(baseline);

        approvalRepository.save(SpatialBaselineApproval.builder()
                .spatialBaselineId(baselineId)
                .versionId(baseline.getCurrentVersionId())
                .projectId(projectId)
                .organizationId(project.getOrganizationId())
                .decision("REJECTED")
                .reviewerId(tenantContext.currentUserId())
                .reviewedAt(OffsetDateTime.now())
                .rejectionReason(req != null ? req.rejectionReason() : "Rejected during baseline review")
                .notes(req != null ? req.notes() : null)
                .build());

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "SPATIAL_BASELINE_REJECTED", "SpatialBaseline", baselineId.toString(),
                Map.of("reason", req != null && req.rejectionReason() != null ? req.rejectionReason() : ""));
        return baseline;
    }

    private SpatialBaseline getBaselineAuthorized(UUID projectId, UUID baselineId) {
        SpatialBaseline baseline = baselineRepository.findById(baselineId)
                .orElseThrow(() -> new ResourceNotFoundException("Spatial baseline not found: " + baselineId));
        if (!baseline.getProjectId().equals(projectId)) {
            throw new BadRequestException("Baseline does not belong to project " + projectId);
        }
        return baseline;
    }

    private Map<String, Object> estimateDensityFromNdvi(double meanNdvi) {
        double vegPct = meanNdvi >= 0.6 ? 85.0 : meanNdvi >= 0.4 ? 65.0 : meanNdvi >= 0.2 ? 38.0 : 12.0;
        return Map.of(
                "vegetated_pct", vegPct,
                "non_vegetated_pct", Math.round((100.0 - vegPct) * 100.0) / 100.0,
                "classification", meanNdvi >= 0.6 ? "DENSE_CANOPY" : meanNdvi >= 0.4 ? "MODERATE_CANOPY" : meanNdvi >= 0.2 ? "SPARSE_VEGETATION" : "BARREN_OR_NON_VEGETATED"
        );
    }

    private double toDouble(Object o) {
        if (o instanceof Number n) return n.doubleValue();
        return 0.0;
    }
}
