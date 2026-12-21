package com.ritam.geospatial.controller;

import com.ritam.document.entity.ExtractedCoordinate;
import com.ritam.geospatial.dto.GeospatialDtos.*;
import com.ritam.geospatial.entity.GeospatialReview;
import com.ritam.geospatial.service.GeospatialService;
import lombok.RequiredArgsConstructor;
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
@RequestMapping("/api/v1/projects/{id}/geospatial")
@RequiredArgsConstructor
public class GeospatialController {

    private final GeospatialService geospatialService;

    @PostMapping("/process")
    public ResponseEntity<Map<String, Object>> process(@PathVariable UUID id) {
        return ResponseEntity.ok(geospatialService.processProjectGeospatial(id));
    }

    @GetMapping("/coordinates")
    public ResponseEntity<List<Map<String, Object>>> coordinates(@PathVariable UUID id) {
        return ResponseEntity.ok(geospatialService.listCoordinates(id));
    }

    @PostMapping("/coordinates")
    public ResponseEntity<ExtractedCoordinate> addCoordinate(
            @PathVariable UUID id,
            @RequestBody ManualCoordinateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(geospatialService.addManualCoordinate(id, request));
    }

    @GetMapping("/geometries")
    public ResponseEntity<Map<String, Object>> geometries(@PathVariable UUID id) {
        return ResponseEntity.ok(geospatialService.getProjectGeometries(id));
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, Object>> importFile(
            @PathVariable UUID id,
            @RequestPart("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED).body(geospatialService.importGeospatialFile(id, file));
    }

    @PostMapping("/boundary/generate")
    public ResponseEntity<GeometryVersionResponse> generateBoundary(
            @PathVariable UUID id,
            @RequestBody(required = false) GenerateBoundaryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(geospatialService.generateBoundary(id, request));
    }

    @PostMapping("/boundary/validate")
    public ResponseEntity<GeometryValidationResult> validateBoundary(
            @PathVariable UUID id,
            @RequestBody BoundaryUpdateRequest request) {
        return ResponseEntity.ok(geospatialService.validateBoundary(id, request));
    }

    @PutMapping("/boundary")
    public ResponseEntity<GeometryVersionResponse> updateBoundary(
            @PathVariable UUID id,
            @RequestBody BoundaryUpdateRequest request) {
        return ResponseEntity.ok(geospatialService.updateBoundaryDraft(id, request));
    }

    @PostMapping("/boundary/submit")
    public ResponseEntity<GeospatialReview> submitBoundary(
            @PathVariable UUID id,
            @RequestBody(required = false) ReviewActionRequest request) {
        return ResponseEntity.ok(geospatialService.submitForApproval(id, request));
    }

    @PostMapping("/boundary/approve")
    @PreAuthorize("hasAnyRole('ADMIN', 'AUTHORITY')")
    public ResponseEntity<Map<String, Object>> approveBoundary(
            @PathVariable UUID id,
            @RequestBody(required = false) ReviewActionRequest request) {
        return ResponseEntity.ok(geospatialService.approveBoundary(id, request));
    }

    @PostMapping("/boundary/reject")
    @PreAuthorize("hasAnyRole('ADMIN', 'AUTHORITY')")
    public ResponseEntity<GeospatialReview> rejectBoundary(
            @PathVariable UUID id,
            @RequestBody(required = false) ReviewActionRequest request) {
        return ResponseEntity.ok(geospatialService.rejectBoundary(id, request));
    }

    @GetMapping("/boundary/history")
    public ResponseEntity<Map<String, Object>> history(@PathVariable UUID id) {
        return ResponseEntity.ok(geospatialService.getBoundaryHistory(id));
    }
}
