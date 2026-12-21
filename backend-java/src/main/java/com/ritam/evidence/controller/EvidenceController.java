package com.ritam.evidence.controller;

import com.ritam.evidence.dto.EvidenceDtos.*;
import com.ritam.evidence.entity.EvidenceRecord;
import com.ritam.evidence.service.EvidenceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/evidence")
@RequiredArgsConstructor
public class EvidenceController {

    private final EvidenceService evidenceService;

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<EvidenceResponse> upload(
            @RequestParam("project_id") UUID projectId,
            @RequestParam(value = "obligation_id", required = false) UUID obligationId,
            @RequestParam(value = "entity_type", required = false) String entityType,
            @RequestParam(value = "entity_id", required = false) String entityId,
            @RequestParam(value = "evidence_type", required = false) String evidenceType,
            @RequestParam(value = "classification", required = false) String classification,
            @RequestParam(value = "lat", required = false) Double lat,
            @RequestParam(value = "lng", required = false) Double lng,
            @RequestPart("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                evidenceService.upload(projectId, obligationId, entityType, entityId, evidenceType, classification, lat, lng, file));
    }

    @GetMapping({"", "/"})
    public ResponseEntity<List<EvidenceResponse>> list(
            @RequestParam(value = "project_id", required = false) UUID projectId) {
        return ResponseEntity.ok(evidenceService.list(projectId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<EvidenceResponse> get(@PathVariable UUID id) {
        return ResponseEntity.ok(evidenceService.getById(id));
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<InputStreamResource> download(@PathVariable UUID id) {
        EvidenceRecord record = evidenceService.getEntityAuthorized(id);
        InputStreamResource resource = new InputStreamResource(evidenceService.downloadStream(id));
        String fileName = record.getFileName() != null ? record.getFileName() : "evidence.bin";
        MediaType mediaType = record.getContentType() != null
                ? MediaType.parseMediaType(record.getContentType())
                : MediaType.APPLICATION_OCTET_STREAM;

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                .contentType(mediaType)
                .body(resource);
    }

    @PostMapping("/{id}/verify")
    @PreAuthorize("hasAnyRole('ADMIN', 'AUTHORITY', 'FIELD_OFFICER')")
    public ResponseEntity<EvidenceResponse> verify(
            @PathVariable UUID id,
            @Valid @RequestBody EvidenceVerifyRequest request) {
        return ResponseEntity.ok(evidenceService.verify(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'AUTHORITY')")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        evidenceService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
