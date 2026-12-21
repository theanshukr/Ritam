package com.ritam.compliance.controller;

import com.ritam.audit.entity.AuditLog;
import com.ritam.compliance.dto.ComplianceDtos.*;
import com.ritam.compliance.service.ComplianceService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/compliance")
@RequiredArgsConstructor
public class ComplianceController {

    private final ComplianceService complianceService;

    @GetMapping("/{projectId}")
    public ResponseEntity<ProjectComplianceResponse> getCompliance(@PathVariable UUID projectId) {
        return ResponseEntity.ok(complianceService.evaluateProjectCompliance(projectId));
    }

    @GetMapping("/{projectId}/obligations")
    public ResponseEntity<List<ObligationComplianceDetail>> getObligationCompliance(@PathVariable UUID projectId) {
        return ResponseEntity.ok(complianceService.evaluateProjectObligations(projectId));
    }

    @GetMapping("/{projectId}/history")
    public ResponseEntity<List<AuditLog>> getComplianceHistory(@PathVariable UUID projectId) {
        return ResponseEntity.ok(complianceService.getComplianceHistory(projectId));
    }
}
