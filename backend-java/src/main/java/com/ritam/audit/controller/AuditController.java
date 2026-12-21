package com.ritam.audit.controller;

import com.ritam.audit.entity.AuditLog;
import com.ritam.audit.repository.AuditLogRepository;
import com.ritam.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/audit")
@RequiredArgsConstructor
public class AuditController {

    private final AuditLogRepository auditLogRepository;
    private final TenantContext tenantContext;

    @GetMapping({"", "/"})
    public ResponseEntity<List<AuditLog>> listAuditLogs() {
        List<AuditLog> logs = tenantContext.isElevatedAuthority()
                ? auditLogRepository.findAll()
                : auditLogRepository.findByOrganizationIdOrderByCreatedAtDesc(tenantContext.currentOrganizationId());
        return ResponseEntity.ok(logs);
    }
}
