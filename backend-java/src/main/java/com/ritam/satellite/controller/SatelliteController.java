package com.ritam.satellite.controller;

import com.ritam.satellite.dto.SatelliteDtos.*;
import com.ritam.satellite.service.SatelliteService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/satellite")
@RequiredArgsConstructor
public class SatelliteController {

    private final SatelliteService satelliteService;

    @RequestMapping(value = "/{projectId}/scenes", method = {RequestMethod.GET, RequestMethod.POST})
    public ResponseEntity<SceneSearchResponse> searchScenes(
            @PathVariable UUID projectId,
            @RequestParam("start_date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam("end_date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(value = "max_cloud_cover", required = false) Double maxCloudCover) {
        return ResponseEntity.ok(satelliteService.searchScenes(projectId, startDate, endDate, maxCloudCover));
    }

    @RequestMapping(value = "/{projectId}/ndvi", method = {RequestMethod.GET, RequestMethod.POST})
    public ResponseEntity<NdviResponse> computeNdvi(
            @PathVariable UUID projectId,
            @RequestParam("start_date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam("end_date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(value = "max_cloud_cover", required = false) Double maxCloudCover) {
        return ResponseEntity.ok(satelliteService.computeAndPersistNdvi(projectId, startDate, endDate, maxCloudCover));
    }

    @RequestMapping(value = "/{projectId}/compare", method = {RequestMethod.GET, RequestMethod.POST})
    public ResponseEntity<CompareResponse> comparePeriods(
            @PathVariable UUID projectId,
            @RequestParam("baseline_date_from") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate baselineFrom,
            @RequestParam("baseline_date_to") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate baselineTo,
            @RequestParam("current_date_from") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate currentFrom,
            @RequestParam("current_date_to") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate currentTo,
            @RequestParam(value = "max_cloud_cover", required = false) Double maxCloudCover) {
        return ResponseEntity.ok(satelliteService.comparePeriods(
                projectId, baselineFrom, baselineTo, currentFrom, currentTo, maxCloudCover));
    }

    @GetMapping("/{projectId}/history")
    public ResponseEntity<List<SatelliteHistoryItem>> history(@PathVariable UUID projectId) {
        return ResponseEntity.ok(satelliteService.getHistory(projectId));
    }

    @GetMapping(value = "/{projectId}/ndvi-overlay", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> ndviOverlay(
            @PathVariable UUID projectId,
            @RequestParam("start_date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam("end_date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(value = "max_cloud_cover", required = false) Double maxCloudCover,
            @RequestParam(defaultValue = "512") int width,
            @RequestParam(defaultValue = "512") int height) {
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .body(satelliteService.getNdviOverlayPng(projectId, startDate, endDate, maxCloudCover, width, height));
    }

    @GetMapping(value = "/{projectId}/true-color", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> trueColor(
            @PathVariable UUID projectId,
            @RequestParam("start_date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam("end_date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(value = "max_cloud_cover", required = false) Double maxCloudCover,
            @RequestParam(defaultValue = "512") int width,
            @RequestParam(defaultValue = "512") int height) {
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .body(satelliteService.getTrueColorPng(projectId, startDate, endDate, maxCloudCover, width, height));
    }
}
