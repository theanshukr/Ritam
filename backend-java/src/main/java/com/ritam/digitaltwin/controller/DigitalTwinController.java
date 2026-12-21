package com.ritam.digitaltwin.controller;

import com.ritam.digitaltwin.dto.DigitalTwinDtos.*;
import com.ritam.digitaltwin.entity.DigitalTwinSnapshot;
import com.ritam.digitaltwin.entity.LifecycleEvent;
import com.ritam.digitaltwin.service.DigitalTwinService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/digital-twin/projects/{projectId}")
@RequiredArgsConstructor
public class DigitalTwinController {

    private final DigitalTwinService digitalTwinService;

    @GetMapping
    public Map<String, Object> overview(@PathVariable UUID projectId) {
        return digitalTwinService.getDigitalTwinOverview(projectId);
    }

    @GetMapping({"/timeline", "/lifecycle"})
    public LifecycleGraphResponse lifecycle(@PathVariable UUID projectId) {
        return digitalTwinService.buildLifecycleGraph(projectId);
    }

    @PostMapping("/lifecycle-events")
    @ResponseStatus(HttpStatus.CREATED)
    public LifecycleEvent registerLifecycleEvent(
            @PathVariable UUID projectId,
            @RequestBody RegisterLifecycleEventRequest request) {
        return digitalTwinService.registerLifecycleEvent(projectId, request);
    }

    @GetMapping({"/metrics", "/environmental-history"})
    public Map<String, Object> environmentalHistory(@PathVariable UUID projectId) {
        return digitalTwinService.getEnvironmentalHistory(projectId);
    }

    @GetMapping("/compliance")
    public Object compliance(@PathVariable UUID projectId) {
        return digitalTwinService.getDigitalTwinOverview(projectId).get("compliance");
    }

    @GetMapping("/inspections")
    public Object inspections(@PathVariable UUID projectId) {
        return digitalTwinService.getDigitalTwinOverview(projectId).get("inspections");
    }

    @GetMapping("/risks")
    public Object risks(@PathVariable UUID projectId) {
        return digitalTwinService.getDigitalTwinOverview(projectId).get("risks");
    }

    @GetMapping("/spatial-layers")
    public Map<String, Object> spatialLayers(@PathVariable UUID projectId) {
        return digitalTwinService.getSpatialLayers(projectId);
    }

    @GetMapping("/reports")
    public Object reports(@PathVariable UUID projectId) {
        return digitalTwinService.getDigitalTwinOverview(projectId).get("reportingAndCommunication");
    }

    @PostMapping("/snapshots")
    @ResponseStatus(HttpStatus.CREATED)
    public DigitalTwinSnapshot captureSnapshot(
            @PathVariable UUID projectId,
            @RequestParam(required = false) String label) {
        return digitalTwinService.captureSnapshot(projectId, label);
    }

    @GetMapping("/snapshots")
    public List<DigitalTwinSnapshot> listSnapshots(@PathVariable UUID projectId) {
        return digitalTwinService.listSnapshots(projectId);
    }
}
