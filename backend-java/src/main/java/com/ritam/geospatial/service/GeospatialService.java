package com.ritam.geospatial.service;

import com.ritam.audit.service.AuditService;
import com.ritam.common.exception.BadRequestException;
import com.ritam.common.exception.ResourceNotFoundException;
import com.ritam.common.util.GeoJsonUtil;
import com.ritam.document.entity.ExtractedCoordinate;
import com.ritam.document.entity.ProjectDocument;
import com.ritam.document.repository.ExtractedCoordinateRepository;
import com.ritam.document.repository.ProjectDocumentRepository;
import com.ritam.geospatial.dto.GeospatialDtos.*;
import com.ritam.geospatial.entity.*;
import com.ritam.geospatial.repository.*;
import com.ritam.project.entity.Project;
import com.ritam.project.repository.ProjectRepository;
import com.ritam.project.service.ProjectService;
import com.ritam.security.TenantContext;
import com.ritam.storage.ObjectStorageService;
import com.ritam.common.util.Sha256Util;
import lombok.RequiredArgsConstructor;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.OffsetDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class GeospatialService {

    private static final GeometryFactory FACTORY = new GeometryFactory(new PrecisionModel(), 4326);

    private final ProjectService projectService;
    private final ProjectRepository projectRepository;
    private final ProjectDocumentRepository documentRepository;
    private final ExtractedCoordinateRepository coordinateRepository;
    private final ProjectGeometryRepository projectGeometryRepository;
    private final ProjectGeometryVersionRepository versionRepository;
    private final ProjectGeometrySourceRepository sourceRepository;
    private final GeospatialReviewRepository reviewRepository;
    private final GeospatialImportJobRepository importJobRepository;
    private final CoordinateIntelligenceEngine coordinateEngine;
    private final GeometryEngineService geometryEngine;
    private final ObjectStorageService storageService;
    private final TenantContext tenantContext;
    private final AuditService auditService;

    @Value("${spring.datasource.driver-class-name:org.postgresql.Driver}")
    private String driverClassName;

    @Transactional
    public Map<String, Object> processProjectGeospatial(UUID projectId) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        List<ExtractedCoordinate> coords = collectProjectCoordinates(projectId);
        coordinateEngine.flagDuplicates(coords);
        coordinateRepository.saveAll(coords);

        GeometryVersionResponse generated = null;
        String note;
        try {
            Geometry geom = geometryEngine.generateFromCoordinates(coords, "POLYGON");
            generated = saveNewGeometryVersion(project, geom, "EPSG:4326", "PHASE1_EXTRACTION", null, null, null, null);
            note = "Candidate boundary generated from extracted coordinates.";
        } catch (BadRequestException ex) {
            note = "Candidate polygon not generated: " + ex.getMessage();
        }

        return Map.of(
                "project_id", projectId,
                "coordinates_count", coords.size(),
                "candidate_geometry", generated != null ? generated : Map.of(),
                "message", note
        );
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listCoordinates(UUID projectId) {
        projectService.getProjectEntityAuthorized(projectId);
        return collectProjectCoordinates(projectId).stream()
                .map(c -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", c.getId());
                    m.put("project_id", c.getProjectId());
                    m.put("document_id", c.getDocumentId());
                    m.put("raw_coordinate_text", c.getRawCoordinateText());
                    m.put("latitude", c.getLatitude());
                    m.put("longitude", c.getLongitude());
                    m.put("easting", c.getEasting());
                    m.put("northing", c.getNorthing());
                    m.put("utm_zone", c.getUtmZone());
                    m.put("utm_hemisphere", c.getUtmHemisphere());
                    m.put("source_crs", c.getSourceCrs());
                    m.put("datum", c.getDatum());
                    m.put("coordinate_format", c.getCoordinateFormat());
                    m.put("classification", c.getClassification());
                    m.put("source_page", c.getSourcePage());
                    m.put("source_text", c.getSourceText());
                    m.put("validation_warnings", c.getValidationWarningsJson());
                    m.put("normalized_point", GeoJsonUtil.toGeoJson(c.getNormalizedPoint()));
                    m.put("review_status", c.getReviewStatus());
                    return m;
                })
                .toList();
    }

    @Transactional
    public ExtractedCoordinate addManualCoordinate(UUID projectId, ManualCoordinateRequest req) {
        projectService.getProjectEntityAuthorized(projectId);
        ExtractedCoordinate coord = coordinateEngine.parseAndNormalize(
                projectId, req.rawCoordinateText(), req.latitude(), req.longitude(),
                req.easting(), req.northing(), req.utmZone(), req.hemisphere(),
                req.sourceCrs(), req.datum(), req.classification());
        return coordinateRepository.save(coord);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getProjectGeometries(UUID projectId) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        ProjectGeometry pg = projectGeometryRepository.findTopByProjectIdOrderByCreatedAtDesc(projectId).orElse(null);
        ProjectGeometryVersion latest = pg != null
                ? versionRepository.findTopByProjectGeometryIdOrderByVersionNumberDesc(pg.getId()).orElse(null)
                : null;

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("project_id", projectId);
        out.put("approved_project_boundary", GeoJsonUtil.toGeoJson(project.getBoundary()));
        out.put("approved_area_hectares", project.getAreaHectares());
        out.put("geometry_status", pg != null ? pg.getStatus() : "NONE");
        out.put("candidate_version", latest != null ? toVersionResponse(latest) : null);
        out.put("reviews", reviewRepository.findByProjectIdOrderByCreatedAtDesc(projectId));
        return out;
    }

    @Transactional
    public Map<String, Object> importGeospatialFile(UUID projectId, MultipartFile file) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Imported geospatial file cannot be empty");
        }
        String name = file.getOriginalFilename() != null ? file.getOriginalFilename() : "upload.geojson";
        String lower = name.toLowerCase();
        String format = lower.endsWith(".kmz") ? "KMZ" : lower.endsWith(".kml") ? "KML" : "GEOJSON";

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (Exception ex) {
            throw new BadRequestException("Failed to read uploaded file");
        }

        String sha256 = Sha256Util.sha256Hex(bytes);
        String objectKey = "geospatial/" + projectId + "/" + UUID.randomUUID() + "-" + name.replaceAll("[^a-zA-Z0-9._-]", "_");
        storageService.upload(objectKey, bytes, file.getContentType());

        try {
            Geometry geom = switch (format) {
                case "KMZ" -> geometryEngine.parseKmzBytes(bytes);
                case "KML" -> geometryEngine.parseKmlBytes(bytes);
                default -> geometryEngine.parseGeoJsonBytes(bytes);
            };

            GeometryVersionResponse version = saveNewGeometryVersion(
                    project, geom, "EPSG:4326", format + "_IMPORT", name, objectKey, sha256, null);

            importJobRepository.save(GeospatialImportJob.builder()
                    .projectId(projectId)
                    .organizationId(project.getOrganizationId())
                    .uploadedBy(tenantContext.currentUserId())
                    .importFormat(format)
                    .originalFilename(name)
                    .objectKey(objectKey)
                    .fileHashSha256(sha256)
                    .status("COMPLETED")
                    .featureCount(geom.getNumGeometries())
                    .build());

            return Map.of("status", "COMPLETED", "import_format", format, "version", version);
        } catch (Exception ex) {
            importJobRepository.save(GeospatialImportJob.builder()
                    .projectId(projectId)
                    .organizationId(project.getOrganizationId())
                    .uploadedBy(tenantContext.currentUserId())
                    .importFormat(format)
                    .originalFilename(name)
                    .objectKey(objectKey)
                    .fileHashSha256(sha256)
                    .status("FAILED")
                    .errorMessagesJson(List.of(ex.getMessage()))
                    .build());
            throw ex;
        }
    }

    @Transactional
    public GeometryVersionResponse generateBoundary(UUID projectId, GenerateBoundaryRequest req) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        List<ExtractedCoordinate> coords = (req != null && req.coordinateIds() != null && !req.coordinateIds().isEmpty())
                ? coordinateRepository.findAllById(req.coordinateIds())
                : collectProjectCoordinates(projectId);

        String type = req != null ? req.geometryType() : "POLYGON";
        Geometry geom = geometryEngine.generateFromCoordinates(coords, type);
        return saveNewGeometryVersion(project, geom, "EPSG:4326", "VERTEX_GENERATION", null, null, null, null);
    }

    @Transactional(readOnly = true)
    public GeometryValidationResult validateBoundary(UUID projectId, BoundaryUpdateRequest req) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        Geometry geom = geometryEngine.parseGeoJsonAny(req.geometry());
        return geometryEngine.validateGeometry(geom, req.sourceCrs(), project);
    }

    @Transactional
    public GeometryVersionResponse updateBoundaryDraft(UUID projectId, BoundaryUpdateRequest req) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        Geometry geom = geometryEngine.parseGeoJsonAny(req.geometry());
        String sourceType = req.sourceType() != null ? req.sourceType() : "MANUAL_EDIT";
        return saveNewGeometryVersion(project, geom, req.sourceCrs() != null ? req.sourceCrs() : "EPSG:4326",
                sourceType, null, null, null, null);
    }

    @Transactional
    public GeospatialReview submitForApproval(UUID projectId, ReviewActionRequest req) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        ProjectGeometry pg = projectGeometryRepository.findTopByProjectIdOrderByCreatedAtDesc(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("No candidate geometry exists for project: " + projectId));
        ProjectGeometryVersion version = versionRepository.findTopByProjectGeometryIdOrderByVersionNumberDesc(pg.getId())
                .orElseThrow(() -> new ResourceNotFoundException("No geometry version found"));

        if ("INVALID".equalsIgnoreCase(version.getValidationStatus())) {
            throw new BadRequestException("Cannot submit invalid geometry for approval. Resolve validation errors first.");
        }

        pg.setStatus("SUBMITTED");
        projectGeometryRepository.save(pg);

        GeospatialReview review = reviewRepository.save(GeospatialReview.builder()
                .projectId(projectId)
                .projectGeometryId(pg.getId())
                .versionId(version.getId())
                .organizationId(project.getOrganizationId())
                .status("SUBMITTED")
                .notes(req != null ? req.notes() : "Submitted for authority approval")
                .validationSummaryJson(Map.of("validation_status", version.getValidationStatus(), "area_hectares", version.getAreaHectares()))
                .build());

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "GEOSPATIAL_BOUNDARY_SUBMITTED", "ProjectGeometry", pg.getId().toString(),
                Map.of("version_number", version.getVersionNumber()));

        return review;
    }

    @Transactional
    public Map<String, Object> approveBoundary(UUID projectId, ReviewActionRequest req) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        ProjectGeometry pg = projectGeometryRepository.findTopByProjectIdOrderByCreatedAtDesc(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("No candidate geometry exists for project: " + projectId));
        ProjectGeometryVersion version = versionRepository.findTopByProjectGeometryIdOrderByVersionNumberDesc(pg.getId())
                .orElseThrow(() -> new ResourceNotFoundException("No geometry version found"));

        if ("INVALID".equalsIgnoreCase(version.getValidationStatus())) {
            throw new BadRequestException("Cannot approve invalid geometry.");
        }

        Geometry geom = version.getGeometryData();
        MultiPolygon mp = toMultiPolygonIfPolygon(geom);

        pg.setStatus("APPROVED");
        pg.setApprovedGeometry(geom);
        pg.setAreaHectares(version.getAreaHectares());
        projectGeometryRepository.save(pg);

        if (mp != null) {
            project.setBoundary(mp);
            project.setAreaHectares(version.getAreaHectares());
            projectRepository.save(project);
        }

        GeospatialReview review = reviewRepository.save(GeospatialReview.builder()
                .projectId(projectId)
                .projectGeometryId(pg.getId())
                .versionId(version.getId())
                .organizationId(project.getOrganizationId())
                .status("APPROVED")
                .reviewerId(tenantContext.currentUserId())
                .reviewedAt(OffsetDateTime.now())
                .notes(req != null ? req.notes() : "Approved authoritative boundary")
                .build());

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "GEOSPATIAL_BOUNDARY_APPROVED", "ProjectGeometry", pg.getId().toString(),
                Map.of("version_number", version.getVersionNumber(), "area_hectares", version.getAreaHectares()));

        return Map.of(
                "project_id", projectId,
                "status", "APPROVED",
                "version_number", version.getVersionNumber(),
                "area_hectares", version.getAreaHectares(),
                "review_id", review.getId()
        );
    }

    @Transactional
    public GeospatialReview rejectBoundary(UUID projectId, ReviewActionRequest req) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        ProjectGeometry pg = projectGeometryRepository.findTopByProjectIdOrderByCreatedAtDesc(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("No candidate geometry exists for project: " + projectId));
        ProjectGeometryVersion version = versionRepository.findTopByProjectGeometryIdOrderByVersionNumberDesc(pg.getId())
                .orElseThrow(() -> new ResourceNotFoundException("No geometry version found"));

        pg.setStatus("REJECTED");
        projectGeometryRepository.save(pg);

        GeospatialReview review = reviewRepository.save(GeospatialReview.builder()
                .projectId(projectId)
                .projectGeometryId(pg.getId())
                .versionId(version.getId())
                .organizationId(project.getOrganizationId())
                .status("REJECTED")
                .reviewerId(tenantContext.currentUserId())
                .reviewedAt(OffsetDateTime.now())
                .rejectionReason(req != null ? req.rejectionReason() : "Rejected during geospatial review")
                .notes(req != null ? req.notes() : null)
                .build());

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "GEOSPATIAL_BOUNDARY_REJECTED", "ProjectGeometry", pg.getId().toString(),
                Map.of("reason", String.valueOf(review.getRejectionReason())));

        return review;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getBoundaryHistory(UUID projectId) {
        projectService.getProjectEntityAuthorized(projectId);
        List<GeometryVersionResponse> versions = versionRepository.findByProjectIdOrderByVersionNumberDesc(projectId)
                .stream().map(this::toVersionResponse).toList();
        List<GeospatialReview> reviews = reviewRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        List<ProjectGeometrySource> sources = sourceRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        return Map.of("versions", versions, "reviews", reviews, "sources", sources);
    }

    private GeometryVersionResponse saveNewGeometryVersion(
            Project project,
            Geometry geom,
            String sourceCrs,
            String sourceType,
            String filename,
            String objectKey,
            String sha256,
            UUID documentId) {

        GeometryValidationResult val = geometryEngine.validateGeometry(geom, sourceCrs, null);

        ProjectGeometry pg = projectGeometryRepository.findTopByProjectIdOrderByCreatedAtDesc(project.getId())
                .orElseGet(() -> projectGeometryRepository.save(ProjectGeometry.builder()
                        .projectId(project.getId())
                        .organizationId(project.getOrganizationId())
                        .geometryType(geom.getGeometryType().toUpperCase())
                        .status("CANDIDATE")
                        .sourceCrs(sourceCrs)
                        .build()));

        ProjectGeometryVersion prev = versionRepository.findTopByProjectGeometryIdOrderByVersionNumberDesc(pg.getId()).orElse(null);
        int nextVer = prev != null ? prev.getVersionNumber() + 1 : 1;

        List<String> combinedWarnings = new ArrayList<>();
        if (val.errors() != null) combinedWarnings.addAll(val.errors());
        if (val.warnings() != null) combinedWarnings.addAll(val.warnings());

        ProjectGeometryVersion version = versionRepository.saveAndFlush(ProjectGeometryVersion.builder()
                .projectGeometryId(pg.getId())
                .projectId(project.getId())
                .versionNumber(nextVer)
                .previousVersionId(prev != null ? prev.getId() : null)
                .geometryData(geom)
                .sourceCrs(sourceCrs)
                .areaHectares(val.areaHectares())
                .sourceType(sourceType)
                .validationStatus(val.validationStatus())
                .validationWarningsJson(combinedWarnings)
                .correctionSuggestionsJson(val.correctionSuggestions())
                .createdBy(tenantContext.currentUserId())
                .build());

        if (driverClassName != null && driverClassName.contains("postgresql")) {
            Double pgArea = projectGeometryRepository.computePostGisVersionAreaHectares(version.getId());
            if (pgArea != null) {
                version.setAreaHectares(pgArea);
                version = versionRepository.save(version);
            }
        }

        pg.setCurrentVersionId(version.getId());
        pg.setGeometryType(geom.getGeometryType().toUpperCase());
        pg.setStatus("CANDIDATE");
        projectGeometryRepository.save(pg);

        sourceRepository.save(ProjectGeometrySource.builder()
                .projectGeometryId(pg.getId())
                .projectId(project.getId())
                .documentId(documentId)
                .sourceType(sourceType)
                .sourceFilename(filename)
                .objectKey(objectKey)
                .fileHashSha256(sha256)
                .originalCrs(sourceCrs)
                .build());

        return toVersionResponse(version);
    }

    private List<ExtractedCoordinate> collectProjectCoordinates(UUID projectId) {
        List<ExtractedCoordinate> all = new ArrayList<>(coordinateRepository.findByProjectIdOrderBySourcePageAsc(projectId));
        List<ProjectDocument> docs = documentRepository.findByProjectIdOrderByUploadedAtDesc(projectId);
        for (ProjectDocument doc : docs) {
            for (ExtractedCoordinate c : coordinateRepository.findByDocumentIdOrderBySourcePageAsc(doc.getId())) {
                if (all.stream().noneMatch(existing -> existing.getId().equals(c.getId()))) {
                    all.add(c);
                }
            }
        }
        return all;
    }

    private MultiPolygon toMultiPolygonIfPolygon(Geometry geom) {
        if (geom instanceof MultiPolygon mp) return mp;
        if (geom instanceof Polygon p) {
            MultiPolygon mp = FACTORY.createMultiPolygon(new Polygon[]{p});
            mp.setSRID(4326);
            return mp;
        }
        return null;
    }

    private GeometryVersionResponse toVersionResponse(ProjectGeometryVersion v) {
        return new GeometryVersionResponse(
                v.getId(), v.getProjectGeometryId(), v.getVersionNumber(), v.getPreviousVersionId(),
                GeoJsonUtil.toGeoJson(v.getGeometryData()), v.getSourceCrs(), v.getAreaHectares(),
                v.getSourceType(), v.getValidationStatus(), v.getValidationWarningsJson(),
                v.getCorrectionSuggestionsJson(), v.getCreatedAt()
        );
    }
}
