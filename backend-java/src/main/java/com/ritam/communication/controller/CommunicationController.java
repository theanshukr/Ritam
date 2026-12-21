package com.ritam.communication.controller;

import com.ritam.communication.entity.*;
import com.ritam.communication.service.CommunicationService;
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
@RequiredArgsConstructor
public class CommunicationController {

    private final CommunicationService commService;

    public record CreateDepartmentRequest(String name, String departmentCode, String category, String officialEmail) {}
    public record AddOfficerRequest(String fullName, String designation, String officialEmail, boolean canApprove) {}
    public record CreateCommRequest(
            UUID projectId, UUID departmentId, UUID recipientOfficerId, UUID attachedReportId,
            String letterType, String subject, String messageBody, List<String> supportingEvidenceRefs,
            boolean statutoryNotice
    ) {}
    public record AckRequest(String responseText) {}

    @PostMapping("/api/v1/departments")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'AUTHORITY')")
    public Department createDepartment(@RequestBody CreateDepartmentRequest req) {
        return commService.createDepartment(req.name(), req.departmentCode(), req.category(), req.officialEmail());
    }

    @GetMapping("/api/v1/departments")
    public List<Department> listDepartments() {
        return commService.listDepartments();
    }

    @PostMapping("/api/v1/departments/{id}/officers")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'AUTHORITY')")
    public DepartmentOfficer addOfficer(@PathVariable UUID id, @RequestBody AddOfficerRequest req) {
        return commService.addOfficer(id, req.fullName(), req.designation(), req.officialEmail(), req.canApprove());
    }

    @GetMapping("/api/v1/departments/{id}/officers")
    public List<DepartmentOfficer> listOfficers(@PathVariable UUID id) {
        return commService.listOfficers(id);
    }

    @PostMapping("/api/v1/communications")
    @ResponseStatus(HttpStatus.CREATED)
    public DepartmentalCommunication createDraft(@RequestBody CreateCommRequest req) {
        return commService.createDraft(
                req.projectId(), req.departmentId(), req.recipientOfficerId(), req.attachedReportId(),
                req.letterType(), req.subject(), req.messageBody(), req.supportingEvidenceRefs(),
                req.statutoryNotice());
    }

    @GetMapping("/api/v1/communications")
    public List<DepartmentalCommunication> listCommunications(@RequestParam(required = false) UUID projectId) {
        return commService.listCommunications(projectId);
    }

    @PostMapping("/api/v1/communications/{id}/submit")
    public DepartmentalCommunication submit(@PathVariable UUID id) {
        return commService.submit(id);
    }

    @PostMapping("/api/v1/communications/{id}/approve")
    @PreAuthorize("hasAnyRole('ADMIN', 'AUTHORITY')")
    public DepartmentalCommunication approve(@PathVariable UUID id) {
        return commService.approve(id);
    }

    @PostMapping("/api/v1/communications/{id}/dispatch")
    @PreAuthorize("hasAnyRole('ADMIN', 'AUTHORITY')")
    public DepartmentalCommunication dispatch(@PathVariable UUID id) {
        return commService.dispatch(id);
    }

    @PostMapping("/api/v1/communications/{id}/acknowledge")
    public DepartmentalCommunication acknowledge(@PathVariable UUID id, @RequestBody(required = false) AckRequest req) {
        return commService.acknowledge(id, req != null ? req.responseText() : null);
    }

    @GetMapping(value = "/api/v1/communications/{id}/letter.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> downloadLetter(@PathVariable UUID id) {
        byte[] pdf = commService.generateOfficialLetterPdf(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"ritam-letter-" + id + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    @GetMapping("/api/v1/notifications")
    public List<NotificationEvent> listNotifications(@RequestParam(required = false) UUID projectId) {
        return commService.listNotifications(projectId);
    }
}
