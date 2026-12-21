package com.ritam.obligation.controller;

import com.ritam.obligation.dto.ObligationDtos.*;
import com.ritam.obligation.service.ObligationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ObligationController {

    private final ObligationService obligationService;

    @PostMapping({"/obligations", "/obligations/"})
    public ResponseEntity<ObligationResponse> createObligation(@Valid @RequestBody ObligationCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(obligationService.createObligation(request));
    }

    @GetMapping({"/obligations", "/obligations/"})
    public ResponseEntity<List<ObligationResponse>> listObligations() {
        return ResponseEntity.ok(obligationService.listObligations());
    }

    @GetMapping("/obligations/{id}")
    public ResponseEntity<ObligationResponse> getObligation(@PathVariable UUID id) {
        return ResponseEntity.ok(obligationService.getObligation(id));
    }

    @GetMapping("/projects/{projectId}/obligations")
    public ResponseEntity<List<ObligationResponse>> listProjectObligations(@PathVariable UUID projectId) {
        return ResponseEntity.ok(obligationService.listByProject(projectId));
    }

    @PutMapping("/obligations/{id}")
    public ResponseEntity<ObligationResponse> updateObligation(
            @PathVariable UUID id,
            @Valid @RequestBody ObligationUpdateRequest request) {
        return ResponseEntity.ok(obligationService.updateObligation(id, request));
    }

    @PatchMapping("/obligations/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'AUTHORITY', 'FIELD_OFFICER')")
    public ResponseEntity<ObligationResponse> updateStatus(
            @PathVariable UUID id,
            @Valid @RequestBody ObligationStatusUpdateRequest request) {
        return ResponseEntity.ok(obligationService.updateStatus(id, request.status()));
    }
}
