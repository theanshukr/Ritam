package com.ritam.satellite.service;

import com.ritam.audit.service.AuditService;
import com.ritam.common.exception.BadRequestException;
import com.ritam.common.util.GeoJsonUtil;
import com.ritam.common.util.Sha256Util;
import com.ritam.config.RitamProperties;
import com.ritam.evidence.entity.EvidenceRecord;
import com.ritam.evidence.entity.EvidenceVerificationStatus;
import com.ritam.evidence.repository.EvidenceRecordRepository;
import com.ritam.integration.copernicus.CopernicusClient;
import com.ritam.integration.copernicus.CopernicusClient.NdviStats;
import com.ritam.integration.copernicus.CopernicusClient.SceneSummary;
import com.ritam.monitoring.entity.ChangeEvent;
import com.ritam.monitoring.repository.ChangeEventRepository;
import com.ritam.project.entity.Project;
import com.ritam.project.repository.ProjectRepository;
import com.ritam.project.service.ProjectService;
import com.ritam.satellite.dto.SatelliteDtos.*;
import com.ritam.satellite.entity.SatelliteScene;
import com.ritam.satellite.repository.SatelliteSceneRepository;
import com.ritam.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.locationtech.jts.geom.Polygon;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SatelliteService {

    private final ProjectService projectService;
    private final ProjectRepository projectRepository;
    private final SatelliteSceneRepository sceneRepository;
    private final ChangeEventRepository changeEventRepository;
    private final EvidenceRecordRepository evidenceRecordRepository;
    private final CopernicusClient copernicusClient;
    private final RitamProperties properties;
    private final TenantContext tenantContext;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public SceneSearchResponse searchScenes(UUID projectId, LocalDate startDate, LocalDate endDate, Double maxCloudCover) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        double[] bbox = requireBbox(project);
        double cloud = maxCloudCover != null ? maxCloudCover : properties.getMonitoring().getDefaultMaxCloudCover();
        List<SceneSummary> scenes = copernicusClient.searchScenes(bbox, startDate, endDate, cloud);
        return new SceneSearchResponse(projectId, scenes.size(), scenes);
    }

    @Transactional
    public NdviResponse computeAndPersistNdvi(UUID projectId, LocalDate startDate, LocalDate endDate, Double maxCloudCover) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        double[] bbox = requireBbox(project);
        double cloud = maxCloudCover != null ? maxCloudCover : properties.getMonitoring().getDefaultMaxCloudCover();

        NdviStats stats = copernicusClient.computeNdviStats(bbox, startDate, endDate, cloud);

        SatelliteScene scene = sceneRepository.save(SatelliteScene.builder()
                .projectId(project.getId())
                .sceneId("S2-L2A-" + startDate + "_" + endDate)
                .acquisitionDate(OffsetDateTime.now())
                .cloudCoverPct(cloud)
                .source("SENTINEL2_L2A_COPERNICUS")
                .provider("Copernicus CDSE")
                .ndviMean(stats.ndviMean())
                .ndviMin(stats.ndviMin())
                .ndviMax(stats.ndviMax())
                .metadataJson(Map.of(
                        "start_date", startDate.toString(),
                        "end_date", endDate.toString(),
                        "sample_count", stats.sampleCount()
                ))
                .build());

        return new NdviResponse(project.getId(), scene.getId(), stats.ndviMean(), stats.ndviMin(), stats.ndviMax(), stats.sampleCount());
    }

    @Transactional
    public CompareResponse comparePeriods(
            UUID projectId,
            LocalDate baselineFrom,
            LocalDate baselineTo,
            LocalDate currentFrom,
            LocalDate currentTo,
            Double maxCloudCover) {

        Project project = projectService.getProjectEntityAuthorized(projectId);
        double[] bbox = requireBbox(project);
        double cloud = maxCloudCover != null ? maxCloudCover : properties.getMonitoring().getDefaultMaxCloudCover();

        NdviStats baseline = copernicusClient.computeNdviStats(bbox, baselineFrom, baselineTo, cloud);
        NdviStats current = copernicusClient.computeNdviStats(bbox, currentFrom, currentTo, cloud);

        double delta = current.ndviMean() - baseline.ndviMean();
        double lossThreshold = properties.getMonitoring().getVegetationLossThreshold();
        double gainThreshold = properties.getMonitoring().getVegetationGainThreshold();

        String classification;
        if (delta < lossThreshold) {
            classification = "VEGETATION_LOSS";
        } else if (delta > gainThreshold) {
            classification = "VEGETATION_GAIN";
        } else {
            classification = "STABLE";
        }

        double absDelta = Math.abs(delta);
        String severity = absDelta > 0.30 ? "CRITICAL"
                : absDelta > 0.20 ? "HIGH"
                : absDelta > 0.10 ? "MEDIUM" : "LOW";

        UUID changeEventId = null;
        UUID evidenceId = null;

        if ("VEGETATION_LOSS".equals(classification)) {
            Polygon affectedPoly = (project.getBoundary() != null && project.getBoundary().getNumGeometries() > 0)
                    ? (Polygon) project.getBoundary().getGeometryN(0)
                    : null;

            ChangeEvent event = changeEventRepository.save(ChangeEvent.builder()
                    .projectId(project.getId())
                    .indicator("NDVI")
                    .changeType("VEGETATION_LOSS")
                    .severity(severity)
                    .confidence(Math.min(0.99, 0.70 + absDelta))
                    .status("POTENTIAL_CHANGE")
                    .location(affectedPoly)
                    .baselineDateFrom(baselineFrom)
                    .baselineDateTo(baselineTo)
                    .currentDateFrom(currentFrom)
                    .currentDateTo(currentTo)
                    .ndviDelta(delta)
                    .evidenceData(Map.of(
                            "baseline_ndvi_mean", baseline.ndviMean(),
                            "current_ndvi_mean", current.ndviMean(),
                            "delta", delta
                    ))
                    .build());
            changeEventId = event.getId();

            String digest = Sha256Util.sha256Hex(project.getId() + "|" + baselineFrom + "|" + currentTo + "|" + delta);
            EvidenceRecord evidence = evidenceRecordRepository.save(EvidenceRecord.builder()
                    .projectId(project.getId())
                    .organizationId(project.getOrganizationId())
                    .entityId(event.getId().toString())
                    .entityType("ChangeEvent")
                    .evidenceType("SATELLITE_NDVI_COMPARISON")
                    .classification("SPECTRAL_ALERT")
                    .fileHashSha256(digest)
                    .uploadedBy(tenantContext.currentUserId())
                    .verificationStatus(EvidenceVerificationStatus.PENDING_REVIEW)
                    .metadataJson(Map.of("ndvi_delta", delta, "severity", severity))
                    .build());
            evidenceId = evidence.getId();

            auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                    "VEGETATION_LOSS_DETECTED", "ChangeEvent", event.getId().toString(),
                    Map.of("ndvi_delta", delta, "severity", severity));
        }

        return new CompareResponse(project.getId(), baseline.ndviMean(), current.ndviMean(),
                delta, classification, severity, changeEventId, evidenceId);
    }

    @Transactional(readOnly = true)
    public List<SatelliteHistoryItem> getHistory(UUID projectId) {
        projectService.getProjectEntityAuthorized(projectId);
        return sceneRepository.findByProjectIdOrderByAcquisitionDateDesc(projectId).stream()
                .map(s -> new SatelliteHistoryItem(
                        s.getId(), s.getProjectId(), s.getSceneId(), s.getAcquisitionDate(),
                        s.getCloudCoverPct(), s.getSource(), s.getProvider(),
                        s.getNdviMean(), s.getNdviMin(), s.getNdviMax(),
                        s.getMetadataJson(), s.getCreatedAt()
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public byte[] getNdviOverlayPng(UUID projectId, LocalDate startDate, LocalDate endDate, Double maxCloudCover, int width, int height) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        double[] bbox = requireBbox(project);
        double cloud = maxCloudCover != null ? maxCloudCover : properties.getMonitoring().getDefaultMaxCloudCover();
        return copernicusClient.fetchNdviOverlayPng(bbox, startDate, endDate, cloud, width, height);
    }

    @Transactional(readOnly = true)
    public byte[] getTrueColorPng(UUID projectId, LocalDate startDate, LocalDate endDate, Double maxCloudCover, int width, int height) {
        // Public tile endpoint for browser <img> / Leaflet overlay requests: load project without requiring JWT
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new BadRequestException("Project not found: " + projectId));
        double[] bbox = requireBbox(project);
        double cloud = maxCloudCover != null ? maxCloudCover : properties.getMonitoring().getDefaultMaxCloudCover();
        return copernicusClient.fetchTrueColorPng(bbox, startDate, endDate, cloud, width, height);
    }

    private double[] requireBbox(Project project) {
        if (project.getBoundary() == null || project.getBoundary().isEmpty()) {
            throw new BadRequestException("Project has no spatial boundary defined");
        }
        return GeoJsonUtil.extractBoundingBox(project.getBoundary());
    }
}
