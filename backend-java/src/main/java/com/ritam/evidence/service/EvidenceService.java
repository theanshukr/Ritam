package com.ritam.evidence.service;

import com.ritam.audit.service.AuditService;
import com.ritam.common.exception.BadRequestException;
import com.ritam.common.exception.ResourceNotFoundException;
import com.ritam.common.util.GeoJsonUtil;
import com.ritam.common.util.Sha256Util;
import com.ritam.evidence.dto.EvidenceDtos.*;
import com.ritam.evidence.entity.EvidenceRecord;
import com.ritam.evidence.entity.EvidenceVerificationStatus;
import com.ritam.evidence.repository.EvidenceRecordRepository;
import com.ritam.obligation.service.ObligationService;
import com.ritam.project.entity.Project;
import com.ritam.project.service.ProjectService;
import com.ritam.security.TenantContext;
import com.ritam.storage.ObjectStorageService;
import lombok.RequiredArgsConstructor;
import org.locationtech.jts.geom.Point;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class EvidenceService {

    private static final long MAX_FILE_BYTES = 25L * 1024 * 1024;
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/jpeg", "image/png", "image/webp", "image/tiff",
            "application/pdf", "application/json", "text/csv"
    );

    private final EvidenceRecordRepository evidenceRecordRepository;
    private final ObjectStorageService storageService;
    private final ProjectService projectService;
    private final ObligationService obligationService;
    private final TenantContext tenantContext;
    private final AuditService auditService;

    @Transactional
    public EvidenceResponse upload(
            UUID projectId,
            UUID obligationId,
            String entityType,
            String entityId,
            String evidenceType,
            String classification,
            Double lat,
            Double lng,
            MultipartFile file) {

        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Evidence file cannot be empty");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new BadRequestException("Evidence file exceeds 25MB limit");
        }
        String contentType = file.getContentType();
        if (contentType != null && !ALLOWED_CONTENT_TYPES.contains(contentType.toLowerCase())) {
            throw new BadRequestException("Unsupported file content type: " + contentType);
        }

        Project project = projectService.getProjectEntityAuthorized(projectId);
        if (obligationId != null) {
            obligationService.getEntityAuthorized(obligationId);
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new BadRequestException("Failed to read uploaded file");
        }

        String sha256 = Sha256Util.sha256Hex(bytes);
        String safeFileName = sanitizeFileName(file.getOriginalFilename());
        String objectKey = "projects/" + project.getId() + "/" + UUID.randomUUID() + "-" + safeFileName;
        String url = storageService.upload(objectKey, bytes, contentType);

        Point point = (lat != null && lng != null) ? GeoJsonUtil.createPoint(lng, lat) : null;

        EvidenceRecord record = evidenceRecordRepository.save(EvidenceRecord.builder()
                .projectId(project.getId())
                .obligationId(obligationId)
                .organizationId(project.getOrganizationId())
                .entityType(entityType != null ? entityType : "Project")
                .entityId(entityId != null ? entityId : project.getId().toString())
                .evidenceType(evidenceType != null ? evidenceType : "FIELD_PHOTO")
                .classification(classification != null ? classification : "SUPPORTING_DOCUMENT")
                .url(url)
                .objectKey(objectKey)
                .fileName(safeFileName)
                .contentType(contentType)
                .fileSizeBytes((long) bytes.length)
                .fileHashSha256(sha256)
                .location(point)
                .uploadedBy(tenantContext.currentUserId())
                .verificationStatus(EvidenceVerificationStatus.UPLOADED)
                .build());

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "EVIDENCE_UPLOADED", "EvidenceRecord", record.getId().toString(),
                Map.of("sha256", sha256, "object_key", objectKey));

        return toResponse(record);
    }

    @Transactional(readOnly = true)
    public List<EvidenceResponse> list(UUID projectId) {
        List<EvidenceRecord> list;
        if (projectId != null) {
            projectService.getProjectEntityAuthorized(projectId);
            list = evidenceRecordRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        } else if (tenantContext.isElevatedAuthority()) {
            list = evidenceRecordRepository.findAll();
        } else {
            list = evidenceRecordRepository.findByOrganizationIdOrderByCreatedAtDesc(tenantContext.currentOrganizationId());
        }
        return list.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public EvidenceRecord getEntityAuthorized(UUID id) {
        EvidenceRecord record = evidenceRecordRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Evidence record not found: " + id));
        tenantContext.assertOrganizationAccess(record.getOrganizationId());
        return record;
    }

    @Transactional(readOnly = true)
    public EvidenceResponse getById(UUID id) {
        return toResponse(getEntityAuthorized(id));
    }

    @Transactional(readOnly = true)
    public InputStream downloadStream(UUID id) {
        EvidenceRecord record = getEntityAuthorized(id);
        if (record.getObjectKey() == null || record.getObjectKey().isBlank()) {
            throw new BadRequestException("Evidence record has no downloadable object key");
        }
        return storageService.download(record.getObjectKey());
    }

    @Transactional
    public EvidenceResponse verify(UUID id, EvidenceVerifyRequest req) {
        EvidenceRecord record = getEntityAuthorized(id);
        if (req.status() == EvidenceVerificationStatus.UPLOADED) {
            throw new BadRequestException("Verification status must transition to PENDING_REVIEW, VERIFIED, or REJECTED");
        }
        record.setVerificationStatus(req.status());
        record.setVerifiedBy(tenantContext.currentUserId());
        record.setVerifiedAt(OffsetDateTime.now());
        record.setVerificationNotes(req.notes());
        record = evidenceRecordRepository.save(record);

        auditService.record(tenantContext.currentUserId(), record.getOrganizationId(),
                "EVIDENCE_VERIFIED", "EvidenceRecord", record.getId().toString(),
                Map.of("verification_status", req.status().name()));

        return toResponse(record);
    }

    @Transactional
    public void delete(UUID id) {
        EvidenceRecord record = getEntityAuthorized(id);
        if (record.getObjectKey() != null && !record.getObjectKey().isBlank()) {
            storageService.delete(record.getObjectKey());
        }
        evidenceRecordRepository.delete(record);
        auditService.record(tenantContext.currentUserId(), record.getOrganizationId(),
                "EVIDENCE_DELETED", "EvidenceRecord", id.toString(),
                Map.of("object_key", String.valueOf(record.getObjectKey())));
    }

    private String sanitizeFileName(String name) {
        if (name == null || name.isBlank()) return "evidence.bin";
        return name.replaceAll("[^a-zA-Z0-9._-]", "_");
    }

    public EvidenceResponse toResponse(EvidenceRecord r) {
        return new EvidenceResponse(
                r.getId(), r.getProjectId(), r.getObligationId(), r.getOrganizationId(),
                r.getEntityId(), r.getEntityType(), r.getEvidenceType(), r.getUrl(),
                r.getObjectKey(), r.getFileName(), r.getContentType(), r.getFileSizeBytes(),
                r.getClassification(), r.getFileHashSha256(),
                GeoJsonUtil.toGeoJson(r.getLocation()),
                r.getUploadedBy(), r.getVerificationStatus(), r.getVerifiedBy(),
                r.getVerifiedAt(), r.getVerificationNotes(), r.getMetadataJson(), r.getCreatedAt()
        );
    }
}
