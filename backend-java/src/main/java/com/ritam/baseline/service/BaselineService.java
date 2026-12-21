package com.ritam.baseline.service;

import com.ritam.audit.service.AuditService;
import com.ritam.baseline.dto.BaselineDtos.*;
import com.ritam.baseline.entity.Baseline;
import com.ritam.baseline.repository.BaselineRepository;
import com.ritam.common.exception.ResourceNotFoundException;
import com.ritam.common.util.GeoJsonUtil;
import com.ritam.project.entity.Project;
import com.ritam.project.service.ProjectService;
import com.ritam.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.locationtech.jts.geom.MultiPolygon;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BaselineService {

    private final BaselineRepository baselineRepository;
    private final ProjectService projectService;
    private final TenantContext tenantContext;
    private final AuditService auditService;

    @Transactional
    public BaselineResponse createBaseline(BaselineCreateRequest req) {
        Project project = projectService.getProjectEntityAuthorized(req.projectId());
        MultiPolygon geom = req.spatialData() != null
                ? GeoJsonUtil.parseMultiPolygon(req.spatialData())
                : project.getBoundary();

        Baseline baseline = baselineRepository.save(Baseline.builder()
                .projectId(project.getId())
                .estimatedTrees(req.estimatedTrees())
                .greenCoverPercentage(req.greenCoverPercentage())
                .vegetationCondition(req.vegetationCondition())
                .sensitiveZonesCount(req.sensitiveZonesCount())
                .spatialData(geom)
                .observationDate(req.observationDate())
                .ndviMean(req.ndviMean())
                .ndviMin(req.ndviMin())
                .ndviMax(req.ndviMax())
                .sourceImageryRef(req.sourceImageryRef())
                .metadataJson(req.metadataJson())
                .responsibleUserId(tenantContext.currentUserId())
                .build());

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "BASELINE_CREATED", "Baseline", baseline.getId().toString(),
                Map.of("project_id", project.getId().toString()));

        return toResponse(baseline);
    }

    @Transactional(readOnly = true)
    public List<BaselineResponse> listBaselines() {
        List<Baseline> list = tenantContext.isElevatedAuthority()
                ? baselineRepository.findAll()
                : baselineRepository.findAllByOrganizationId(tenantContext.currentOrganizationId());
        return list.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public BaselineResponse getBaseline(UUID id) {
        Baseline baseline = baselineRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Baseline not found: " + id));
        projectService.getProjectEntityAuthorized(baseline.getProjectId());
        return toResponse(baseline);
    }

    @Transactional(readOnly = true)
    public List<BaselineResponse> listByProject(UUID projectId) {
        projectService.getProjectEntityAuthorized(projectId);
        return baselineRepository.findByProjectIdOrderByCreatedAtDesc(projectId)
                .stream().map(this::toResponse).toList();
    }

    @Transactional
    public BaselineResponse updateBaseline(UUID id, BaselineUpdateRequest req) {
        Baseline baseline = baselineRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Baseline not found: " + id));
        Project project = projectService.getProjectEntityAuthorized(baseline.getProjectId());

        if (req.estimatedTrees() != null) baseline.setEstimatedTrees(req.estimatedTrees());
        if (req.greenCoverPercentage() != null) baseline.setGreenCoverPercentage(req.greenCoverPercentage());
        if (req.vegetationCondition() != null) baseline.setVegetationCondition(req.vegetationCondition());
        if (req.sensitiveZonesCount() != null) baseline.setSensitiveZonesCount(req.sensitiveZonesCount());
        if (req.spatialData() != null) baseline.setSpatialData(GeoJsonUtil.parseMultiPolygon(req.spatialData()));
        if (req.observationDate() != null) baseline.setObservationDate(req.observationDate());
        if (req.ndviMean() != null) baseline.setNdviMean(req.ndviMean());
        if (req.ndviMin() != null) baseline.setNdviMin(req.ndviMin());
        if (req.ndviMax() != null) baseline.setNdviMax(req.ndviMax());
        if (req.sourceImageryRef() != null) baseline.setSourceImageryRef(req.sourceImageryRef());
        if (req.metadataJson() != null) baseline.setMetadataJson(req.metadataJson());

        baseline = baselineRepository.save(baseline);
        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "BASELINE_UPDATED", "Baseline", baseline.getId().toString(),
                Map.of("project_id", project.getId().toString()));
        return toResponse(baseline);
    }

    private BaselineResponse toResponse(Baseline b) {
        return new BaselineResponse(
                b.getId(),
                b.getProjectId(),
                b.getEstimatedTrees(),
                b.getGreenCoverPercentage(),
                b.getVegetationCondition(),
                b.getSensitiveZonesCount(),
                GeoJsonUtil.toGeoJson(b.getSpatialData()),
                b.getObservationDate(),
                b.getNdviMean(),
                b.getNdviMin(),
                b.getNdviMax(),
                b.getSourceImageryRef(),
                b.getMetadataJson(),
                b.getResponsibleUserId(),
                b.getCreatedAt(),
                b.getUpdatedAt()
        );
    }
}
