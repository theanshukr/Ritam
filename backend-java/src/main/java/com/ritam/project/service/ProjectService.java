package com.ritam.project.service;

import com.ritam.audit.service.AuditService;
import com.ritam.common.exception.ResourceNotFoundException;
import com.ritam.common.util.GeoJsonUtil;
import com.ritam.project.dto.ProjectDtos.*;
import com.ritam.project.entity.Project;
import com.ritam.project.entity.ProjectStatus;
import com.ritam.project.repository.ProjectRepository;
import com.ritam.security.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.locationtech.jts.geom.MultiPolygon;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final TenantContext tenantContext;
    private final AuditService auditService;

    @Value("${spring.datasource.driver-class-name:org.postgresql.Driver}")
    private String driverClassName;

    @Transactional(readOnly = true)
    public List<ProjectResponse> listProjects() {
        List<Project> projects = tenantContext.isElevatedAuthority()
                ? projectRepository.findAll()
                : projectRepository.findByOrganizationIdOrderByCreatedAtDesc(tenantContext.currentOrganizationId());
        return projects.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public ProjectResponse getProject(UUID id) {
        return toResponse(getProjectEntityAuthorized(id));
    }

    @Transactional(readOnly = true)
    public Project getProjectEntityAuthorized(UUID id) {
        Project project = projectRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + id));
        tenantContext.assertOrganizationAccess(project.getOrganizationId());
        return project;
    }

    @Transactional
    public ProjectResponse createProject(ProjectCreateRequest req) {
        MultiPolygon boundary = GeoJsonUtil.parseMultiPolygon(req.geojsonBoundary());
        UUID orgId = tenantContext.currentOrganizationId();

        Project project = projectRepository.saveAndFlush(Project.builder()
                .name(req.name())
                .description(req.description())
                .status(ProjectStatus.BASELINE_PENDING)
                .organizationId(orgId)
                .boundary(boundary)
                .build());

        double areaHectares = computeGeodeticArea(project);
        project.setAreaHectares(areaHectares);
        project = projectRepository.save(project);

        auditService.record(tenantContext.currentUserId(), orgId, "PROJECT_CREATED", "Project",
                project.getId().toString(), Map.of("name", project.getName(), "area_hectares", areaHectares));

        return toResponse(project);
    }

    @Transactional
    public ProjectResponse updateProject(UUID id, ProjectUpdateRequest req) {
        Project project = getProjectEntityAuthorized(id);
        if (req.name() != null && !req.name().isBlank()) project.setName(req.name());
        if (req.description() != null) project.setDescription(req.description());
        if (req.status() != null) project.setStatus(req.status());
        if (req.geojsonBoundary() != null) {
            MultiPolygon boundary = GeoJsonUtil.parseMultiPolygon(req.geojsonBoundary());
            project.setBoundary(boundary);
            project = projectRepository.saveAndFlush(project);
            project.setAreaHectares(computeGeodeticArea(project));
        }
        project = projectRepository.save(project);

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(), "PROJECT_UPDATED",
                "Project", project.getId().toString(), Map.of("status", project.getStatus().name()));

        return toResponse(project);
    }

    @Transactional
    public void deleteProject(UUID id) {
        Project project = getProjectEntityAuthorized(id);
        projectRepository.delete(project);
        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(), "PROJECT_DELETED",
                "Project", id.toString(), Map.of("name", project.getName()));
    }

    private double computeGeodeticArea(Project project) {
        if (driverClassName != null && driverClassName.contains("postgresql")) {
            Double postgisArea = projectRepository.computePostGisGeodeticAreaHectares(project.getId());
            if (postgisArea != null) return postgisArea;
        }
        return GeoJsonUtil.computeGeodesicAreaHectares(project.getBoundary());
    }

    private ProjectResponse toResponse(Project p) {
        return new ProjectResponse(
                p.getId(),
                p.getName(),
                p.getDescription(),
                p.getStatus(),
                p.getOrganizationId(),
                p.getAreaHectares(),
                GeoJsonUtil.toGeoJson(p.getBoundary()),
                p.getCreatedAt(),
                p.getUpdatedAt()
        );
    }
}
