package com.ritam.satellite.controller;

import com.ritam.satellite.entity.SatelliteAcquisitionJob;
import com.ritam.satellite.entity.SatelliteMission;
import com.ritam.satellite.entity.SatelliteObservation;
import com.ritam.satellite.entity.SatelliteRasterAsset;
import com.ritam.satellite.service.SatelliteIntelligenceService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/projects/{projectId}/satellite")
@RequiredArgsConstructor
public class SatelliteIntelligenceController {

    private final SatelliteIntelligenceService service;

    @PostMapping("/search")
    public ResponseEntity<List<SatelliteObservation>> search(
            @PathVariable UUID projectId,
            @RequestParam(defaultValue = "SENTINEL_2") SatelliteMission mission,
            @RequestParam("start_date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam("end_date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(value = "max_cloud_cover", required = false) Double maxCloudCover) {
        return ResponseEntity.ok(service.searchAndCatalog(projectId, mission, startDate, endDate, maxCloudCover));
    }

    @GetMapping("/observations")
    public ResponseEntity<List<SatelliteObservation>> listObservations(@PathVariable UUID projectId) {
        return ResponseEntity.ok(service.listObservations(projectId));
    }

    @PostMapping("/observations/{obsId}/acquire")
    public ResponseEntity<SatelliteAcquisitionJob> acquire(
            @PathVariable UUID projectId,
            @PathVariable UUID obsId,
            @RequestParam(defaultValue = "true") boolean async) {
        return ResponseEntity.ok(service.acquireObservation(projectId, obsId, async));
    }

    @GetMapping("/jobs")
    public ResponseEntity<List<SatelliteAcquisitionJob>> listJobs(@PathVariable UUID projectId) {
        return ResponseEntity.ok(service.listJobs(projectId));
    }

    @GetMapping("/assets")
    public ResponseEntity<List<SatelliteRasterAsset>> listAssets(@PathVariable UUID projectId) {
        return ResponseEntity.ok(service.listAssets(projectId));
    }
}
