package com.ritam.satellite.service;

import com.ritam.audit.service.AuditService;
import com.ritam.common.exception.BadRequestException;
import com.ritam.common.exception.ResourceNotFoundException;
import com.ritam.common.util.GeoJsonUtil;
import com.ritam.common.util.Sha256Util;
import com.ritam.project.entity.Project;
import com.ritam.project.service.ProjectService;
import com.ritam.satellite.entity.*;
import com.ritam.satellite.provider.SatelliteDataProvider;
import com.ritam.satellite.provider.SatelliteDataProvider.AcquiredProduct;
import com.ritam.satellite.provider.SatelliteDataProvider.DiscoveredScene;
import com.ritam.satellite.repository.*;
import com.ritam.security.TenantContext;
import com.ritam.storage.ObjectStorageService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
public class SatelliteIntelligenceService {

    private final Map<SatelliteMission, SatelliteDataProvider> providers;
    private final ProjectService projectService;
    private final SatelliteObservationRepository observationRepository;
    private final SatelliteAcquisitionJobRepository jobRepository;
    private final SatelliteRasterAssetRepository assetRepository;
    private final ObjectStorageService storageService;
    private final TenantContext tenantContext;
    private final AuditService auditService;

    public SatelliteIntelligenceService(
            List<SatelliteDataProvider> providerList,
            ProjectService projectService,
            SatelliteObservationRepository observationRepository,
            SatelliteAcquisitionJobRepository jobRepository,
            SatelliteRasterAssetRepository assetRepository,
            ObjectStorageService storageService,
            TenantContext tenantContext,
            AuditService auditService) {
        this.providers = providerList.stream().collect(Collectors.toMap(SatelliteDataProvider::mission, Function.identity()));
        this.projectService = projectService;
        this.observationRepository = observationRepository;
        this.jobRepository = jobRepository;
        this.assetRepository = assetRepository;
        this.storageService = storageService;
        this.tenantContext = tenantContext;
        this.auditService = auditService;
    }

    @Transactional
    public List<SatelliteObservation> searchAndCatalog(
            UUID projectId,
            SatelliteMission mission,
            LocalDate startDate,
            LocalDate endDate,
            Double maxCloudCover) {

        Project project = projectService.getProjectEntityAuthorized(projectId);
        if (project.getBoundary() == null || project.getBoundary().isEmpty()) {
            throw new BadRequestException("Project must have a boundary before searching satellite observations");
        }
        SatelliteMission targetMission = mission != null ? mission : SatelliteMission.SENTINEL_2;
        SatelliteDataProvider provider = providers.get(targetMission);
        if (provider == null) {
            throw new BadRequestException("No satellite provider registered for mission: " + targetMission);
        }

        double[] bbox = GeoJsonUtil.extractBoundingBox(project.getBoundary());
        double cloud = maxCloudCover != null ? maxCloudCover : 20.0;

        List<DiscoveredScene> discovered = provider.search(bbox, startDate, endDate, cloud);
        List<SatelliteObservation> saved = new ArrayList<>();

        for (DiscoveredScene d : discovered) {
            SatelliteObservation obs = observationRepository
                    .findByProjectIdAndSceneIdAndMission(projectId, d.sceneId(), d.mission())
                    .orElseGet(() -> SatelliteObservation.builder()
                            .projectId(projectId)
                            .organizationId(project.getOrganizationId())
                            .sceneId(d.sceneId())
                            .mission(d.mission())
                            .providerName(provider.providerName())
                            .acquisitionDate(parseDate(d.acquisitionDate()))
                            .processingLevel(d.processingLevel())
                            .cloudCoverPct(d.cloudCoverPct())
                            .polarization(d.polarization())
                            .spatialResolutionM(d.spatialResolutionM())
                            .availableBandsJson(d.availableBands())
                            .accessUrl(d.accessUrl())
                            .availabilityStatus("DISCOVERED")
                            .build());
            saved.add(observationRepository.save(obs));
        }
        return saved;
    }

    @Transactional(readOnly = true)
    public List<SatelliteObservation> listObservations(UUID projectId) {
        projectService.getProjectEntityAuthorized(projectId);
        return observationRepository.findByProjectIdOrderByAcquisitionDateDesc(projectId);
    }

    @Transactional(readOnly = true)
    public List<SatelliteAcquisitionJob> listJobs(UUID projectId) {
        projectService.getProjectEntityAuthorized(projectId);
        return jobRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
    }

    @Transactional(readOnly = true)
    public List<SatelliteRasterAsset> listAssets(UUID projectId) {
        projectService.getProjectEntityAuthorized(projectId);
        return assetRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
    }

    @Transactional
    public SatelliteAcquisitionJob acquireObservation(UUID projectId, UUID observationId, boolean async) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        SatelliteObservation obs = observationRepository.findById(observationId)
                .orElseThrow(() -> new ResourceNotFoundException("Satellite observation not found: " + observationId));
        if (!obs.getProjectId().equals(projectId)) {
            throw new BadRequestException("Observation does not belong to project " + projectId);
        }

        // Prevent duplicate active jobs
        Optional<SatelliteAcquisitionJob> existing = jobRepository.findTopByObservationIdOrderByCreatedAtDesc(observationId);
        if (existing.isPresent() && List.of("QUEUED", "DOWNLOADING", "PROCESSING", "PROCESSED").contains(existing.get().getStatus())) {
            return existing.get();
        }

        int attempt = existing.map(j -> j.getAttemptCount() + 1).orElse(1);
        obs.setAvailabilityStatus("QUEUED");
        observationRepository.save(obs);

        SatelliteAcquisitionJob job = jobRepository.save(SatelliteAcquisitionJob.builder()
                .projectId(projectId)
                .observationId(observationId)
                .organizationId(project.getOrganizationId())
                .sceneId(obs.getSceneId())
                .mission(obs.getMission())
                .status("QUEUED")
                .attemptCount(attempt)
                .progressPct(10)
                .startedAt(OffsetDateTime.now())
                .build());

        if (async) {
            executeAcquisitionAsync(job.getId(), tenantContext.currentUserId());
        } else {
            executeAcquisitionSync(job.getId(), tenantContext.currentUserId());
            job = jobRepository.findById(job.getId()).orElse(job);
        }
        return job;
    }

    @Async
    public void executeAcquisitionAsync(UUID jobId, UUID actorUserId) {
        executeAcquisitionSync(jobId, actorUserId);
    }

    @Transactional
    public void executeAcquisitionSync(UUID jobId, UUID actorUserId) {
        SatelliteAcquisitionJob job = jobRepository.findById(jobId)
                .orElseThrow(() -> new ResourceNotFoundException("Acquisition job not found: " + jobId));
        SatelliteObservation obs = observationRepository.findById(job.getObservationId())
                .orElseThrow(() -> new ResourceNotFoundException("Observation not found: " + job.getObservationId()));
        Project project = projectService.getProjectEntityAuthorized(job.getProjectId());

        try {
            job.setStatus("DOWNLOADING");
            job.setProgressPct(40);
            obs.setAvailabilityStatus("DOWNLOADING");
            jobRepository.save(job);
            observationRepository.save(obs);

            SatelliteDataProvider provider = providers.get(obs.getMission());
            double[] bbox = GeoJsonUtil.extractBoundingBox(project.getBoundary());
            LocalDate obsDate = obs.getAcquisitionDate() != null ? obs.getAcquisitionDate().toLocalDate() : LocalDate.now();
            double cloud = obs.getCloudCoverPct() != null ? obs.getCloudCoverPct() : 20.0;

            job.setStatus("PROCESSING");
            job.setProgressPct(70);
            obs.setAvailabilityStatus("PROCESSING");
            jobRepository.save(job);
            observationRepository.save(obs);

            AcquiredProduct product = provider.acquireAndProcess(obs.getSceneId(), bbox, obsDate, cloud);
            String sha256 = Sha256Util.sha256Hex(product.payload());
            String objectKey = "satellite/" + project.getId() + "/" + obs.getSceneId() + "-" + product.assetType().toLowerCase() + ".png";
            String url = storageService.upload(objectKey, product.payload(), product.contentType());

            assetRepository.save(SatelliteRasterAsset.builder()
                    .projectId(project.getId())
                    .observationId(obs.getId())
                    .organizationId(project.getOrganizationId())
                    .assetType(product.assetType())
                    .objectKey(objectKey)
                    .storageUrl(url)
                    .fileHashSha256(sha256)
                    .fileSizeBytes((long) product.payload().length)
                    .crs("EPSG:4326")
                    .resolutionM(product.resolutionM())
                    .qualityScore(obs.getCloudCoverPct() != null ? Math.max(0.0, 100.0 - obs.getCloudCoverPct()) : 100.0)
                    .processingParamsJson(product.processingParams())
                    .statisticsJson(product.statistics())
                    .build());

            obs.setAvailabilityStatus("PROCESSED");
            obs.setMetadataJson(product.statistics());
            observationRepository.save(obs);

            job.setStatus("PROCESSED");
            job.setProgressPct(100);
            job.setCompletedAt(OffsetDateTime.now());
            jobRepository.save(job);

            auditService.record(actorUserId, project.getOrganizationId(),
                    "SATELLITE_OBSERVATION_PROCESSED", "SatelliteObservation", obs.getId().toString(),
                    Map.of("scene_id", obs.getSceneId(), "mission", obs.getMission().name(), "sha256", sha256));
        } catch (Exception ex) {
            log.error("Satellite acquisition failed for job {}: {}", jobId, ex.getMessage());
            obs.setAvailabilityStatus("FAILED");
            observationRepository.save(obs);

            job.setStatus("FAILED");
            job.setErrorMessage(ex.getMessage());
            job.setCompletedAt(OffsetDateTime.now());
            jobRepository.save(job);
        }
    }

    private OffsetDateTime parseDate(String iso) {
        if (iso == null || iso.isBlank()) return OffsetDateTime.now();
        try {
            return OffsetDateTime.parse(iso);
        } catch (Exception ex) {
            return OffsetDateTime.now();
        }
    }
}
