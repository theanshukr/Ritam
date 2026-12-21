package com.ritam.baseline.controller;

import com.ritam.baseline.dto.SpatialBaselineDtos.*;
import com.ritam.baseline.entity.SpatialBaseline;
import com.ritam.baseline.service.SpatialBaselineService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/projects/{projectId}/spatial-baselines")
@RequiredArgsConstructor
public class SpatialBaselineController {

    private final SpatialBaselineService service;

    @PostMapping({"", "/"})
    public ResponseEntity<Map<String, Object>> create(
            @PathVariable UUID projectId,
            @Valid @RequestBody CreateSpatialBaselineRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createBaseline(projectId, request));
    }

    @GetMapping({"", "/"})
    public ResponseEntity<List<SpatialBaseline>> list(@PathVariable UUID projectId) {
        return ResponseEntity.ok(service.listBaselines(projectId));
    }

    @GetMapping("/{baselineId}")
    public ResponseEntity<Map<String, Object>> get(
            @PathVariable UUID projectId,
            @PathVariable UUID baselineId) {
        return ResponseEntity.ok(service.getBaselineDetail(projectId, baselineId));
    }

    @GetMapping("/{baselineId}/history")
    public ResponseEntity<Map<String, Object>> history(
            @PathVariable UUID projectId,
            @PathVariable UUID baselineId) {
        return ResponseEntity.ok(service.getBaselineHistory(projectId, baselineId));
    }

    @PostMapping("/{baselineId}/submit")
    public ResponseEntity<SpatialBaseline> submit(
            @PathVariable UUID projectId,
            @PathVariable UUID baselineId,
            @RequestBody(required = false) BaselineReviewRequest request) {
        return ResponseEntity.ok(service.submitForReview(projectId, baselineId, request));
    }

    @PostMapping("/{baselineId}/approve")
    @PreAuthorize("hasAnyRole('ADMIN', 'AUTHORITY')")
    public ResponseEntity<SpatialBaseline> approve(
            @PathVariable UUID projectId,
            @PathVariable UUID baselineId,
            @RequestBody(required = false) BaselineReviewRequest request) {
        return ResponseEntity.ok(service.approveBaseline(projectId, baselineId, request));
    }

    @PostMapping("/{baselineId}/reject")
    @PreAuthorize("hasAnyRole('ADMIN', 'AUTHORITY')")
    public ResponseEntity<SpatialBaseline> reject(
            @PathVariable UUID projectId,
            @PathVariable UUID baselineId,
            @RequestBody(required = false) BaselineReviewRequest request) {
        return ResponseEntity.ok(service.rejectBaseline(projectId, baselineId, request));
    }
}
