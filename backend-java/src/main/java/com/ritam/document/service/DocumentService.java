package com.ritam.document.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ritam.audit.service.AuditService;
import com.ritam.common.exception.BadRequestException;
import com.ritam.common.exception.ResourceNotFoundException;
import com.ritam.common.util.GeoJsonUtil;
import com.ritam.common.util.Sha256Util;
import com.ritam.document.dto.DocumentDtos.*;
import com.ritam.document.entity.*;
import com.ritam.document.repository.*;
import com.ritam.geospatial.entity.ProjectGeometry;
import com.ritam.geospatial.entity.ProjectGeometryVersion;
import com.ritam.geospatial.repository.ProjectGeometryRepository;
import com.ritam.geospatial.repository.ProjectGeometryVersionRepository;
import com.ritam.obligation.entity.EnvironmentalObligation;
import com.ritam.obligation.entity.ObligationCategory;
import com.ritam.obligation.entity.ObligationStatus;
import com.ritam.obligation.repository.EnvironmentalObligationRepository;
import com.ritam.project.entity.Project;
import com.ritam.project.repository.ProjectRepository;
import com.ritam.project.service.ProjectService;
import com.ritam.security.TenantContext;
import com.ritam.storage.ObjectStorageService;
import lombok.RequiredArgsConstructor;
import org.locationtech.jts.geom.MultiPolygon;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;

@Service
@RequiredArgsConstructor
public class DocumentService {

    private static final long MAX_DOC_BYTES = 50L * 1024 * 1024;
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(".pdf", ".kml", ".kmz", ".geojson", ".json", ".png", ".jpg", ".jpeg");

    private final ProjectDocumentRepository documentRepository;
    private final DocumentPageRepository pageRepository;
    private final DocumentProcessingJobRepository jobRepository;
    private final DocumentExtractionRepository extractionRepository;
    private final ExtractedProjectInformationRepository projectInfoRepository;
    private final ExtractedCoordinateRepository coordinateRepository;
    private final ProjectGeometryReviewRepository geometryReviewRepository;
    private final ExtractedObligationRepository extractedObligationRepository;
    private final DocumentApprovalHistoryRepository approvalHistoryRepository;
    private final EnvironmentalObligationRepository officialObligationRepository;
    private final ProjectGeometryRepository projectGeometryRepository;
    private final ProjectGeometryVersionRepository projectGeometryVersionRepository;
    private final ProjectRepository projectRepository;
    private final ProjectService projectService;
    private final ObjectStorageService storageService;
    private final DocumentProcessingOrchestrator orchestrator;
    private final TenantContext tenantContext;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    @Transactional
    public DocumentUploadResponse upload(UUID projectId, DocumentCategory category, MultipartFile file, boolean async) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Document file cannot be empty");
        }
        if (file.getSize() > MAX_DOC_BYTES) {
            throw new BadRequestException("Document exceeds 50MB limit");
        }
        String originalName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "document.pdf";
        String lower = originalName.toLowerCase();
        if (ALLOWED_EXTENSIONS.stream().noneMatch(lower::endsWith)) {
            throw new BadRequestException("Unsupported document format: " + originalName);
        }

        UUID orgId = tenantContext.currentOrganizationId();
        if (projectId != null) {
            Project p = projectService.getProjectEntityAuthorized(projectId);
            orgId = p.getOrganizationId();
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new BadRequestException("Failed to read uploaded document");
        }

        String sha256 = Sha256Util.sha256Hex(bytes);
        String safeName = originalName.replaceAll("[^a-zA-Z0-9._-]", "_");
        String projFolder = projectId != null ? projectId.toString() : "unassigned";
        String objectKey = "tenants/" + orgId + "/projects/" + projFolder + "/documents/" + UUID.randomUUID() + "-" + safeName;
        String url = storageService.upload(objectKey, bytes, file.getContentType());

        ProjectDocument doc = documentRepository.save(ProjectDocument.builder()
                .organizationId(orgId)
                .projectId(projectId)
                .uploadedBy(tenantContext.currentUserId())
                .originalFilename(originalName)
                .mimeType(file.getContentType())
                .fileSizeBytes((long) bytes.length)
                .fileHashSha256(sha256)
                .objectKey(objectKey)
                .storageUrl(url)
                .documentCategory(category != null ? category : DocumentCategory.ENVIRONMENTAL_CLEARANCE)
                .processingStatus(DocumentProcessingStatus.UPLOADED)
                .build());

        jobRepository.save(DocumentProcessingJob.builder()
                .documentId(doc.getId())
                .status(DocumentProcessingStatus.UPLOADED)
                .attemptCount(0)
                .processingLogsJson(List.of("Document uploaded to MinIO with SHA-256 " + sha256))
                .build());

        auditService.record(tenantContext.currentUserId(), orgId, "DOCUMENT_UPLOADED", "ProjectDocument",
                doc.getId().toString(), Map.of("filename", originalName, "sha256", sha256));

        if (async) {
            orchestrator.processAsync(doc.getId());
        }

        return new DocumentUploadResponse(doc.getId(), doc.getProjectId(), doc.getOriginalFilename(),
                doc.getDocumentCategory(), doc.getProcessingStatus(), doc.getFileHashSha256(), doc.getUploadedAt());
    }

    @Transactional(readOnly = true)
    public List<ProjectDocument> listDocuments() {
        return tenantContext.isElevatedAuthority()
                ? documentRepository.findAll()
                : documentRepository.findByOrganizationIdOrderByUploadedAtDesc(tenantContext.currentOrganizationId());
    }

    @Transactional(readOnly = true)
    public ProjectDocument getAuthorizedDocument(UUID id) {
        ProjectDocument doc = documentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found: " + id));
        tenantContext.assertOrganizationAccess(doc.getOrganizationId());
        return doc;
    }

    @Transactional(readOnly = true)
    public InputStream downloadDocument(UUID id) {
        ProjectDocument doc = getAuthorizedDocument(id);
        return storageService.download(doc.getObjectKey());
    }

    @Transactional(readOnly = true)
    public DocumentStatusResponse getStatus(UUID id) {
        ProjectDocument doc = getAuthorizedDocument(id);
        DocumentProcessingJob job = jobRepository.findTopByDocumentIdOrderByCreatedAtDesc(id).orElse(null);
        return new DocumentStatusResponse(
                doc.getId(),
                doc.getProcessingStatus(),
                doc.getPageCount(),
                job != null ? job.getAttemptCount() : 0,
                job != null ? job.getDurationMs() : null,
                job != null ? job.getErrorMessage() : null,
                job != null ? job.getProcessingLogsJson() : List.of()
        );
    }

    @Transactional
    public DocumentStatusResponse triggerProcessing(UUID id) {
        ProjectDocument doc = getAuthorizedDocument(id);
        orchestrator.processDocumentSync(doc.getId());
        return getStatus(id);
    }

    @Transactional(readOnly = true)
    public List<DocumentPage> getPages(UUID id) {
        getAuthorizedDocument(id);
        return pageRepository.findByDocumentIdOrderByPageNumberAsc(id);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getCoordinates(UUID id) {
        getAuthorizedDocument(id);
        return coordinateRepository.findByDocumentIdOrderBySourcePageAsc(id).stream()
                .map(c -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", c.getId());
                    m.put("raw_coordinate_text", c.getRawCoordinateText());
                    m.put("latitude", c.getLatitude());
                    m.put("longitude", c.getLongitude());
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

    @Transactional(readOnly = true)
    public List<ExtractedObligation> getObligations(UUID id) {
        getAuthorizedDocument(id);
        return extractedObligationRepository.findByDocumentIdOrderBySourcePageAsc(id);
    }

    @Transactional(readOnly = true)
    public ExtractionBundleResponse getExtractionBundle(UUID id) {
        ProjectDocument doc = getAuthorizedDocument(id);
        DocumentExtraction ext = extractionRepository.findTopByDocumentIdOrderByCreatedAtDesc(id).orElse(null);
        ExtractedProjectInformation info = projectInfoRepository.findByDocumentId(id).orElse(null);
        ProjectGeometryReview geom = geometryReviewRepository.findTopByDocumentIdOrderByCreatedAtDesc(id).orElse(null);
        List<DocumentApprovalHistory> history = approvalHistoryRepository.findByDocumentIdOrderByCreatedAtDesc(id);

        Map<String, Object> geomMap = null;
        if (geom != null) {
            geomMap = new LinkedHashMap<>();
            geomMap.put("id", geom.getId());
            geomMap.put("source_crs", geom.getSourceCrs());
            geomMap.put("validation_warnings", geom.getValidationWarningsJson());
            geomMap.put("review_status", geom.getReviewStatus());
            geomMap.put("generated_geometry", GeoJsonUtil.toGeoJson(geom.getGeneratedGeometry()));
        }

        return new ExtractionBundleResponse(
                doc.getId(),
                doc.getProjectId(),
                doc.getOriginalFilename(),
                doc.getProcessingStatus(),
                ext != null ? objectMapper.convertValue(ext, new TypeReference<>() {}) : null,
                info != null ? objectMapper.convertValue(info, new TypeReference<>() {}) : null,
                geomMap,
                history.stream().map(h -> objectMapper.<Map<String, Object>>convertValue(h, new TypeReference<>() {})).toList()
        );
    }

    @Transactional
    public ExtractedProjectInformation updateProjectInformation(UUID documentId, ExtractedProjectUpdateRequest req) {
        ProjectDocument doc = getAuthorizedDocument(documentId);
        ExtractedProjectInformation info = projectInfoRepository.findByDocumentId(documentId)
                .orElseThrow(() -> new ResourceNotFoundException("No extracted project info for document: " + documentId));

        if (req.projectName() != null) info.setProjectName(req.projectName());
        if (req.projectRefNumber() != null) info.setProjectRefNumber(req.projectRefNumber());
        if (req.projectType() != null) info.setProjectType(req.projectType());
        if (req.description() != null) info.setDescription(req.description());
        if (req.developer() != null) info.setDeveloper(req.developer());
        if (req.tenderHolder() != null) info.setTenderHolder(req.tenderHolder());
        if (req.contractor() != null) info.setContractor(req.contractor());
        if (req.executingAgency() != null) info.setExecutingAgency(req.executingAgency());
        if (req.regulatoryAuthority() != null) info.setRegulatoryAuthority(req.regulatoryAuthority());
        if (req.ecNumber() != null) info.setEcNumber(req.ecNumber());
        if (req.clearanceCategory() != null) info.setClearanceCategory(req.clearanceCategory());
        if (req.state() != null) info.setState(req.state());
        if (req.district() != null) info.setDistrict(req.district());
        if (req.village() != null) info.setVillage(req.village());
        if (req.projectArea() != null) info.setProjectArea(req.projectArea());
        if (req.projectAreaUnit() != null) info.setProjectAreaUnit(req.projectAreaUnit());
        if (req.commencementDate() != null) info.setCommencementDate(req.commencementDate());
        if (req.completionDate() != null) info.setCompletionDate(req.completionDate());

        info.setReviewStatus("EDITED_PENDING_APPROVAL");
        info = projectInfoRepository.save(info);

        recordApprovalHistory(doc, "PROJECT_INFO", info.getId().toString(), "EDITED", "Project information edited by reviewer");
        return info;
    }

    @Transactional
    public ExtractedCoordinate approveCoordinate(UUID coordId, CoordinateUpdateRequest req) {
        ExtractedCoordinate coord = coordinateRepository.findById(coordId)
                .orElseThrow(() -> new ResourceNotFoundException("Coordinate not found: " + coordId));
        ProjectDocument doc = getAuthorizedDocument(coord.getDocumentId());

        if (req != null) {
            if (req.latitude() != null) coord.setLatitude(req.latitude());
            if (req.longitude() != null) coord.setLongitude(req.longitude());
            if (req.sourceCrs() != null) coord.setSourceCrs(req.sourceCrs());
            if (req.classification() != null) coord.setClassification(req.classification());
        }
        if (coord.getLatitude() != null && coord.getLongitude() != null) {
            coord.setNormalizedPoint(GeoJsonUtil.createPoint(coord.getLongitude(), coord.getLatitude()));
        }
        coord.setReviewStatus("APPROVED");
        coord.setApprovedBy(tenantContext.currentUserId());
        coord.setApprovedAt(OffsetDateTime.now());
        coord = coordinateRepository.save(coord);

        recordApprovalHistory(doc, "COORDINATE", coord.getId().toString(), "APPROVED", "Coordinate verified and approved");
        return coord;
    }

    @Transactional
    public ExtractedObligation approveExtractedObligation(UUID obId, String notes) {
        ExtractedObligation eo = extractedObligationRepository.findById(obId)
                .orElseThrow(() -> new ResourceNotFoundException("Extracted obligation not found: " + obId));
        ProjectDocument doc = getAuthorizedDocument(eo.getDocumentId());

        eo.setReviewStatus("APPROVED");
        eo.setReviewedBy(tenantContext.currentUserId());
        eo.setReviewedAt(OffsetDateTime.now());
        eo.setReviewNotes(notes);

        // Promote into authoritative environmental_obligations if project is linked
        if (eo.getProjectId() != null && eo.getPromotedObligationId() == null) {
            promoteObligation(doc, eo);
        }

        eo = extractedObligationRepository.save(eo);
        recordApprovalHistory(doc, "OBLIGATION", eo.getId().toString(), "APPROVED", notes);
        return eo;
    }

    @Transactional
    public Map<String, Object> confirmDocumentForProject(UUID projectId, UUID documentId, ReviewDecisionPayload payload) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        ProjectDocument doc = getAuthorizedDocument(documentId);
        if (doc.getProjectId() != null && !doc.getProjectId().equals(projectId)) {
            throw new BadRequestException("Document is already linked to a different project: " + doc.getProjectId());
        }
        if (doc.getProjectId() == null) {
            doc.setProjectId(projectId);
            doc = documentRepository.save(doc);
        }

        List<ExtractedCoordinate> coords = coordinateRepository.findByDocumentIdOrderBySourcePageAsc(documentId);
        for (ExtractedCoordinate c : coords) {
            if (c.getProjectId() == null) {
                c.setProjectId(projectId);
                coordinateRepository.save(c);
            }
        }

        List<ExtractedObligation> obligations = extractedObligationRepository.findByDocumentIdOrderBySourcePageAsc(documentId);
        for (ExtractedObligation eo : obligations) {
            boolean changed = false;
            if (eo.getProjectId() == null) {
                eo.setProjectId(projectId);
                changed = true;
            }
            if ("APPROVED".equalsIgnoreCase(eo.getReviewStatus()) && eo.getPromotedObligationId() == null) {
                promoteObligation(doc, eo);
                changed = true;
            }
            if (changed) {
                extractedObligationRepository.save(eo);
            }
        }

        Map<String, Object> res = new LinkedHashMap<>(reviewOrApproveDocument(documentId, payload, true));
        res.put("project_id", project.getId());
        return res;
    }

    @Transactional
    public ExtractedObligation rejectExtractedObligation(UUID obId, String notes) {
        ExtractedObligation eo = extractedObligationRepository.findById(obId)
                .orElseThrow(() -> new ResourceNotFoundException("Extracted obligation not found: " + obId));
        ProjectDocument doc = getAuthorizedDocument(eo.getDocumentId());

        eo.setReviewStatus("REJECTED");
        eo.setReviewedBy(tenantContext.currentUserId());
        eo.setReviewedAt(OffsetDateTime.now());
        eo.setReviewNotes(notes);
        eo = extractedObligationRepository.save(eo);

        recordApprovalHistory(doc, "OBLIGATION", eo.getId().toString(), "REJECTED", notes);
        return eo;
    }

    @Transactional
    public Map<String, Object> reviewOrApproveDocument(UUID documentId, ReviewDecisionPayload payload, boolean finalApprove) {
        ProjectDocument doc = getAuthorizedDocument(documentId);

        if (payload != null && payload.geojsonBoundary() != null) {
            MultiPolygon approvedBoundary = GeoJsonUtil.parseMultiPolygon(payload.geojsonBoundary());
            ProjectGeometryReview review = geometryReviewRepository.findTopByDocumentIdOrderByCreatedAtDesc(documentId)
                    .orElse(ProjectGeometryReview.builder()
                            .documentId(documentId)
                            .organizationId(doc.getOrganizationId())
                            .sourceCrs("EPSG:4326")
                            .build());
            review.setGeneratedGeometry(approvedBoundary);
            review.setReviewStatus("APPROVED");
            review.setReviewedBy(tenantContext.currentUserId());
            review.setReviewedAt(OffsetDateTime.now());
            review.setNotes(payload.notes());
            geometryReviewRepository.save(review);
            recordApprovalHistory(doc, "GEOMETRY", review.getId().toString(), "APPROVED", payload.notes());

            if (doc.getProjectId() != null) {
                Project project = projectService.getProjectEntityAuthorized(doc.getProjectId());
                double areaHa = GeoJsonUtil.computeGeodesicAreaHectares(approvedBoundary);
                project.setBoundary(approvedBoundary);
                project.setAreaHectares(areaHa);
                projectRepository.save(project);

                ProjectGeometry pg = projectGeometryRepository.findTopByProjectIdOrderByCreatedAtDesc(doc.getProjectId())
                        .orElseGet(() -> projectGeometryRepository.save(ProjectGeometry.builder()
                                .projectId(doc.getProjectId())
                                .organizationId(project.getOrganizationId())
                                .geometryType(approvedBoundary.getGeometryType())
                                .status("CANDIDATE")
                                .sourceCrs("EPSG:4326")
                                .build()));
                int nextVersion = projectGeometryVersionRepository.findTopByProjectGeometryIdOrderByVersionNumberDesc(pg.getId())
                        .map(v -> v.getVersionNumber() + 1)
                        .orElse(1);
                ProjectGeometryVersion version = projectGeometryVersionRepository.save(ProjectGeometryVersion.builder()
                        .projectGeometryId(pg.getId())
                        .projectId(doc.getProjectId())
                        .versionNumber(nextVersion)
                        .previousVersionId(pg.getCurrentVersionId())
                        .geometryData(approvedBoundary)
                        .sourceCrs("EPSG:4326")
                        .areaHectares(areaHa)
                        .sourceType("PHASE1_DOCUMENT_APPROVAL")
                        .validationStatus("VALID")
                        .createdBy(tenantContext.currentUserId())
                        .build());
                pg.setGeometryType(approvedBoundary.getGeometryType());
                pg.setStatus("APPROVED");
                pg.setApprovedGeometry(approvedBoundary);
                pg.setAreaHectares(areaHa);
                pg.setCurrentVersionId(version.getId());
                projectGeometryRepository.save(pg);
            }
        }

        if (finalApprove) {
            ExtractedProjectInformation info = projectInfoRepository.findByDocumentId(documentId)
                    .orElseThrow(() -> new BadRequestException("Cannot approve document before extraction completes"));
            info.setReviewStatus("APPROVED");
            info.setApprovedBy(tenantContext.currentUserId());
            info.setApprovedAt(OffsetDateTime.now());
            projectInfoRepository.save(info);

            doc.setProcessingStatus(DocumentProcessingStatus.APPROVED);
            documentRepository.save(doc);

            recordApprovalHistory(doc, "FINAL_CONFIRMATION", doc.getId().toString(), "APPROVED",
                    payload != null ? payload.notes() : "Authoritative approval granted");
        } else {
            recordApprovalHistory(doc, "EXTRACTION", doc.getId().toString(),
                    payload != null && payload.decision() != null ? payload.decision() : "REVIEWED",
                    payload != null ? payload.notes() : null);
        }

        return Map.of("document_id", doc.getId(), "processing_status", doc.getProcessingStatus());
    }

    private void promoteObligation(ProjectDocument doc, ExtractedObligation eo) {
        EnvironmentalObligation official = officialObligationRepository.save(EnvironmentalObligation.builder()
                .projectId(eo.getProjectId())
                .organizationId(eo.getOrganizationId())
                .category(mapCategory(eo.getCategory()))
                .description(eo.getDescription())
                .requiredTarget(eo.getTargetQuantity() != null ? eo.getTargetQuantity() : 0.0)
                .targetUnit(eo.getUnit() != null ? eo.getUnit() : "UNITS")
                .deadline(parseDeadlineSafely(eo.getDeadline()))
                .status(ObligationStatus.PENDING)
                .complianceCriteriaJson(Map.of(
                        "source_document_id", doc.getId().toString(),
                        "source_page", eo.getSourcePage() != null ? eo.getSourcePage() : 1,
                        "regulatory_reference", eo.getRegulatoryReference() != null ? eo.getRegulatoryReference() : ""
                ))
                .build());
        eo.setPromotedObligationId(official.getId());
    }

    private OffsetDateTime parseDeadlineSafely(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        try {
            return OffsetDateTime.parse(trimmed);
        } catch (Exception ignored) {}
        try {
            return LocalDateTime.parse(trimmed).atOffset(ZoneOffset.UTC);
        } catch (Exception ignored) {}
        try {
            return LocalDate.parse(trimmed).atStartOfDay(ZoneOffset.UTC).toOffsetDateTime();
        } catch (Exception ignored) {}
        return null;
    }

    private void recordApprovalHistory(ProjectDocument doc, String scope, String entityId, String decision, String notes) {
        approvalHistoryRepository.save(DocumentApprovalHistory.builder()
                .documentId(doc.getId())
                .organizationId(doc.getOrganizationId())
                .approvalScope(scope)
                .entityId(entityId)
                .decision(decision)
                .actorId(tenantContext.currentUserId())
                .notes(notes)
                .build());
        auditService.record(tenantContext.currentUserId(), doc.getOrganizationId(),
                "DOCUMENT_" + scope + "_" + decision, "ProjectDocument", doc.getId().toString(),
                Map.of("entity_id", entityId, "decision", decision));
    }

    private ObligationCategory mapCategory(String raw) {
        if (raw == null) return ObligationCategory.OTHER_REGULATORY_CONDITIONS;
        String norm = raw.trim().toUpperCase().replace(" ", "_").replace("-", "_");
        for (ObligationCategory c : ObligationCategory.values()) {
            if (c.name().equals(norm)) return c;
        }
        if (norm.contains("AFFORESTATION")) return ObligationCategory.COMPENSATORY_AFFORESTATION;
        if (norm.contains("PLANTATION")) return ObligationCategory.TREE_PLANTATION;
        if (norm.contains("SURVIVAL")) return ObligationCategory.TREE_SURVIVAL;
        if (norm.contains("VEGETATION") || norm.contains("GREENBELT")) return ObligationCategory.VEGETATION_CONSERVATION;
        if (norm.contains("RESTORATION")) return ObligationCategory.LAND_RESTORATION;
        if (norm.contains("WATER")) return ObligationCategory.WATER_CONSERVATION;
        if (norm.contains("MITIGATION")) return ObligationCategory.ENVIRONMENTAL_MITIGATION;
        return ObligationCategory.OTHER_REGULATORY_CONDITIONS;
    }
}
