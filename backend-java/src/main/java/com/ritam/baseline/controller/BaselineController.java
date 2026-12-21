package com.ritam.baseline.controller;

import com.ritam.baseline.dto.BaselineDtos.*;
import com.ritam.baseline.service.BaselineService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class BaselineController {

    private final BaselineService baselineService;

    @PostMapping({"/baselines", "/baselines/"})
    public ResponseEntity<BaselineResponse> createBaseline(@Valid @RequestBody BaselineCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(baselineService.createBaseline(request));
    }

    @GetMapping({"/baselines", "/baselines/"})
    public ResponseEntity<List<BaselineResponse>> listBaselines() {
        return ResponseEntity.ok(baselineService.listBaselines());
    }

    @GetMapping("/baselines/{id}")
    public ResponseEntity<BaselineResponse> getBaseline(@PathVariable UUID id) {
        return ResponseEntity.ok(baselineService.getBaseline(id));
    }

    @GetMapping("/projects/{projectId}/baselines")
    public ResponseEntity<List<BaselineResponse>> listProjectBaselines(@PathVariable UUID projectId) {
        return ResponseEntity.ok(baselineService.listByProject(projectId));
    }

    @PutMapping("/baselines/{id}")
    public ResponseEntity<BaselineResponse> updateBaseline(
            @PathVariable UUID id,
            @Valid @RequestBody BaselineUpdateRequest request) {
        return ResponseEntity.ok(baselineService.updateBaseline(id, request));
    }
}
