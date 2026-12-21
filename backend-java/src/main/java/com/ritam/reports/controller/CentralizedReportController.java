package com.ritam.reports.controller;

import com.ritam.reports.entity.EnvironmentalReport;
import com.ritam.reports.entity.ReportTemplate;
import com.ritam.reports.service.CentralizedReportingService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/reports")
@RequiredArgsConstructor
public class CentralizedReportController {

    private final CentralizedReportingService reportingService;

    public record GenerateReportRequest(
            UUID projectId,
            String reportType,
            String title,
            UUID templateId,
            UUID previousVersionId
    ) {}

    public record ReviewReportRequest(String comments) {}

    @GetMapping
    public List<EnvironmentalReport> list(
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) String reportType,
            @RequestParam(required = false) String reviewStatus,
            @RequestParam(required = false) Boolean includeArchived) {
        return reportingService.listReports(projectId, reportType, reviewStatus, includeArchived);
    }

    @PostMapping("/generate")
    @ResponseStatus(HttpStatus.CREATED)
    public EnvironmentalReport generate(@RequestBody GenerateReportRequest request) {
        return reportingService.generateReport(
                request.projectId(), request.reportType(), request.title(),
                request.templateId(), request.previousVersionId());
    }

    @GetMapping("/{reportId}")
    public EnvironmentalReport get(@PathVariable UUID reportId) {
        return reportingService.getReportAuthorized(reportId);
    }

    @GetMapping(value = "/{reportId}/download", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> download(@PathVariable UUID reportId) {
        byte[] pdf = reportingService.downloadReportPdf(reportId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"ritam-report-" + reportId + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    @PostMapping("/{reportId}/submit-review")
    public EnvironmentalReport submitReview(
            @PathVariable UUID reportId,
            @RequestBody(required = false) ReviewReportRequest req) {
        return reportingService.submitForReview(reportId, req != null ? req.comments() : null);
    }

    @PostMapping("/{reportId}/approve")
    @PreAuthorize("hasAnyRole('ADMIN', 'AUTHORITY')")
    public EnvironmentalReport approve(
            @PathVariable UUID reportId,
            @RequestBody(required = false) ReviewReportRequest req) {
        return reportingService.approveReport(reportId, req != null ? req.comments() : null);
    }

    @PostMapping("/{reportId}/reject")
    @PreAuthorize("hasAnyRole('ADMIN', 'AUTHORITY')")
    public EnvironmentalReport reject(
            @PathVariable UUID reportId,
            @RequestBody(required = false) ReviewReportRequest req) {
        return reportingService.rejectReport(reportId, req != null ? req.comments() : null);
    }

    @PostMapping("/{reportId}/archive")
    @PreAuthorize("hasAnyRole('ADMIN', 'AUTHORITY')")
    public EnvironmentalReport archive(@PathVariable UUID reportId) {
        return reportingService.archiveReport(reportId);
    }

    @PostMapping("/templates")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'AUTHORITY')")
    public ReportTemplate createTemplate(@RequestBody ReportTemplate template) {
        return reportingService.createTemplate(template);
    }

    @GetMapping("/templates")
    public List<ReportTemplate> listTemplates() {
        return reportingService.listTemplates();
    }
}
