package com.ritam.document.controller;

import com.ritam.document.dto.DocumentDtos.*;
import com.ritam.document.entity.*;
import com.ritam.document.service.DocumentService;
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
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class DocumentController {

    private final DocumentService documentService;

    @PostMapping(value = "/documents/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<DocumentUploadResponse> upload(
            @RequestParam(value = "project_id", required = false) UUID projectId,
            @RequestParam(value = "category", required = false) DocumentCategory category,
            @RequestParam(value = "async", defaultValue = "true") boolean async,
            @RequestPart("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(documentService.upload(projectId, category, file, async));
    }

    @GetMapping({"/documents", "/documents/"})
    public ResponseEntity<List<ProjectDocument>> list() {
        return ResponseEntity.ok(documentService.listDocuments());
    }

    @GetMapping("/documents/{id}")
    public ResponseEntity<ProjectDocument> get(@PathVariable UUID id) {
        return ResponseEntity.ok(documentService.getAuthorizedDocument(id));
    }

    @GetMapping("/documents/{id}/download")
    public ResponseEntity<InputStreamResource> download(@PathVariable UUID id) {
        ProjectDocument doc = documentService.getAuthorizedDocument(id);
        MediaType type = doc.getMimeType() != null
                ? MediaType.parseMediaType(doc.getMimeType())
                : MediaType.APPLICATION_PDF;
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + doc.getOriginalFilename() + "\"")
                .contentType(type)
                .body(new InputStreamResource(documentService.downloadDocument(id)));
    }

    @GetMapping("/documents/{id}/status")
    public ResponseEntity<DocumentStatusResponse> status(@PathVariable UUID id) {
        return ResponseEntity.ok(documentService.getStatus(id));
    }

    @PostMapping("/documents/{id}/process")
    public ResponseEntity<DocumentStatusResponse> process(@PathVariable UUID id) {
        return ResponseEntity.ok(documentService.triggerProcessing(id));
    }

    @GetMapping("/documents/{id}/extraction")
    public ResponseEntity<ExtractionBundleResponse> extraction(@PathVariable UUID id) {
        return ResponseEntity.ok(documentService.getExtractionBundle(id));
    }

    @PutMapping("/documents/{id}/extraction")
    public ResponseEntity<ExtractedProjectInformation> updateExtraction(
            @PathVariable UUID id,
            @RequestBody ExtractedProjectUpdateRequest request) {
        return ResponseEntity.ok(documentService.updateProjectInformation(id, request));
    }

    @GetMapping("/documents/{id}/pages")
    public ResponseEntity<List<DocumentPage>> pages(@PathVariable UUID id) {
        return ResponseEntity.ok(documentService.getPages(id));
    }

    @GetMapping("/documents/{id}/coordinates")
    public ResponseEntity<List<Map<String, Object>>> coordinates(@PathVariable UUID id) {
        return ResponseEntity.ok(documentService.getCoordinates(id));
    }

    @GetMapping("/documents/{id}/obligations")
    public ResponseEntity<List<ExtractedObligation>> obligations(@PathVariable UUID id) {
        return ResponseEntity.ok(documentService.getObligations(id));
    }

    @PostMapping("/documents/{id}/review")
    public ResponseEntity<Map<String, Object>> review(
            @PathVariable UUID id,
            @RequestBody(required = false) ReviewDecisionPayload payload) {
        return ResponseEntity.ok(documentService.reviewOrApproveDocument(id, payload, false));
    }

    @PostMapping("/documents/{id}/approve")
    @PreAuthorize("hasAnyRole('ADMIN', 'AUTHORITY')")
    public ResponseEntity<Map<String, Object>> approve(
            @PathVariable UUID id,
            @RequestBody(required = false) ReviewDecisionPayload payload) {
        return ResponseEntity.ok(documentService.reviewOrApproveDocument(id, payload, true));
    }

    @PostMapping("/coordinates/{id}/approve")
    public ResponseEntity<ExtractedCoordinate> approveCoordinate(
            @PathVariable UUID id,
            @RequestBody(required = false) CoordinateUpdateRequest request) {
        return ResponseEntity.ok(documentService.approveCoordinate(id, request));
    }

    @PostMapping("/obligations/{id}/approve")
    @PreAuthorize("hasAnyRole('ADMIN', 'AUTHORITY', 'FIELD_OFFICER')")
    public ResponseEntity<ExtractedObligation> approveObligation(
            @PathVariable UUID id,
            @RequestBody(required = false) ReviewDecisionPayload payload) {
        return ResponseEntity.ok(documentService.approveExtractedObligation(id, payload != null ? payload.notes() : null));
    }

    @PostMapping("/obligations/{id}/reject")
    @PreAuthorize("hasAnyRole('ADMIN', 'AUTHORITY', 'FIELD_OFFICER')")
    public ResponseEntity<ExtractedObligation> rejectObligation(
            @PathVariable UUID id,
            @RequestBody(required = false) ReviewDecisionPayload payload) {
        return ResponseEntity.ok(documentService.rejectExtractedObligation(id, payload != null ? payload.notes() : null));
    }

    @PostMapping("/projects/{id}/documents/confirm")
    @PreAuthorize("hasAnyRole('ADMIN', 'AUTHORITY')")
    public ResponseEntity<Map<String, Object>> confirmProjectDocument(
            @PathVariable UUID id,
            @RequestParam("document_id") UUID documentId,
            @RequestBody(required = false) ReviewDecisionPayload payload) {
        return ResponseEntity.ok(documentService.confirmDocumentForProject(id, documentId, payload));
    }
}
