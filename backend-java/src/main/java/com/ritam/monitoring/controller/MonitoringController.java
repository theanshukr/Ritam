package com.ritam.monitoring.controller;

import com.ritam.monitoring.dto.MonitoringDtos.*;
import com.ritam.monitoring.service.MonitoringService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/monitoring")
@RequiredArgsConstructor
public class MonitoringController {

    private final MonitoringService monitoringService;

    @GetMapping({"", "/"})
    public ResponseEntity<List<ChangeEventResponse>> list(
            @RequestParam(value = "project_id", required = false) UUID projectId) {
        return ResponseEntity.ok(monitoringService.listChangeEvents(projectId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ChangeEventResponse> get(@PathVariable UUID id) {
        return ResponseEntity.ok(monitoringService.getChangeEvent(id));
    }

    @PostMapping("/{id}/review")
    @PreAuthorize("hasAnyRole('ADMIN', 'AUTHORITY', 'FIELD_OFFICER')")
    public ResponseEntity<ReviewResultResponse> review(
            @PathVariable UUID id,
            @Valid @RequestBody ReviewDecisionRequest request) {
        return ResponseEntity.ok(monitoringService.reviewChangeEvent(id, request));
    }
}
