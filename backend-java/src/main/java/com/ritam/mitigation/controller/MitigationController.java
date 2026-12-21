package com.ritam.mitigation.controller;

import com.ritam.mitigation.dto.MitigationDtos.*;
import com.ritam.mitigation.service.MitigationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/actions")
@RequiredArgsConstructor
public class MitigationController {

    private final MitigationService mitigationService;

    @GetMapping({"", "/"})
    public ResponseEntity<List<ActionResponse>> list(@RequestParam(value = "project_id", required = false) UUID projectId) {
        return ResponseEntity.ok(mitigationService.list(projectId));
    }

    @PostMapping({"", "/"})
    public ResponseEntity<ActionResponse> create(@Valid @RequestBody ActionCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(mitigationService.create(request));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ActionResponse> get(@PathVariable UUID id) {
        return ResponseEntity.ok(mitigationService.get(id));
    }

    @PatchMapping("/{id}")
    public ResponseEntity<ActionResponse> update(
            @PathVariable UUID id,
            @Valid @RequestBody ActionUpdateRequest request) {
        return ResponseEntity.ok(mitigationService.update(id, request));
    }
}
