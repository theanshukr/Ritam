package com.ritam.reports.controller;

import com.ritam.reports.service.ReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    @GetMapping("/{projectId}/summary")
    public ResponseEntity<Map<String, Object>> summary(@PathVariable UUID projectId) {
        return ResponseEntity.ok(reportService.getSummaryReport(projectId));
    }

    @GetMapping("/{projectId}/compliance")
    public ResponseEntity<Map<String, Object>> compliance(@PathVariable UUID projectId) {
        return ResponseEntity.ok(reportService.getComplianceReport(projectId));
    }

    @GetMapping("/{projectId}/evidence")
    public ResponseEntity<Map<String, Object>> evidence(@PathVariable UUID projectId) {
        return ResponseEntity.ok(reportService.getEvidenceReport(projectId));
    }

    @GetMapping(value = "/{projectId}/export", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> exportPdf(@PathVariable UUID projectId) {
        byte[] pdf = reportService.exportProjectPdf(projectId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"ritam-report-" + projectId + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }
}
