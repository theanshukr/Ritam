package com.ritam.treeverification.controller;

import com.ritam.treeverification.entity.*;
import com.ritam.treeverification.service.Detectree2VerificationService;
import com.ritam.treeverification.service.Detectree2VerificationService.CompareRunsRequest;
import com.ritam.treeverification.service.Detectree2VerificationService.ReviewAnomalyRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/projects/{projectId}/detectree2")
@RequiredArgsConstructor
public class Detectree2VerificationController {

    private final Detectree2VerificationService service;

    @PostMapping(value = "/datasets", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public TreeVerificationDataset uploadDataset(
            @PathVariable UUID projectId,
            @RequestParam("dataset_type") String datasetType,
            @RequestParam(value = "capture_date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate captureDate,
            @RequestParam(value = "source_provider", required = false) String sourceProvider,
            @RequestPart("file") MultipartFile file) {
        return service.uploadDataset(projectId, datasetType, captureDate, sourceProvider, file);
    }

    @GetMapping("/datasets")
    public List<TreeVerificationDataset> listDatasets(@PathVariable UUID projectId) {
        return service.listDatasets(projectId);
    }

    @PostMapping("/datasets/{datasetId}/detect")
    @ResponseStatus(HttpStatus.CREATED)
    public TreeDetectionRun runDetection(
            @PathVariable UUID projectId,
            @PathVariable UUID datasetId,
            @RequestParam(value = "confidence_threshold", required = false) Double confidenceThreshold) {
        return service.runDetection(projectId, datasetId, confidenceThreshold);
    }

    @GetMapping("/runs")
    public List<TreeDetectionRun> listRuns(@PathVariable UUID projectId) {
        return service.listRuns(projectId);
    }

    @GetMapping("/runs/{runId}/crowns")
    public List<Map<String, Object>> listRunCrowns(@PathVariable UUID projectId, @PathVariable UUID runId) {
        return service.listRunCrownsGeoJson(projectId, runId);
    }

    @PostMapping("/compare")
    public Map<String, Object> compareRuns(
            @PathVariable UUID projectId,
            @RequestBody CompareRunsRequest request) {
        return service.compareRuns(projectId, request);
    }

    @GetMapping("/matches")
    public List<TreeCrownTemporalMatch> listMatches(@PathVariable UUID projectId) {
        return service.listMatches(projectId);
    }

    @GetMapping("/comparisons")
    public List<TreeComparisonAssessment> listComparisons(@PathVariable UUID projectId) {
        return service.listComparisons(projectId);
    }

    @GetMapping("/anomalies")
    public List<TreeChangeAnomaly> listAnomalies(@PathVariable UUID projectId) {
        return service.listAnomalies(projectId);
    }

    @PostMapping("/anomalies/{anomalyId}/review")
    @PreAuthorize("hasAnyRole('ADMIN', 'AUTHORITY', 'FIELD_OFFICER')")
    public TreeChangeAnomaly reviewAnomaly(
            @PathVariable UUID projectId,
            @PathVariable UUID anomalyId,
            @RequestBody ReviewAnomalyRequest request) {
        return service.reviewAnomaly(projectId, anomalyId, request);
    }

    @GetMapping("/anomalies/{anomalyId}/reviews")
    public List<TreeVerificationReview> listReviews(
            @PathVariable UUID projectId,
            @PathVariable UUID anomalyId) {
        return service.listAnomalyReviews(projectId, anomalyId);
    }
}
