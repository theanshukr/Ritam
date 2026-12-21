package com.ritam.communication.service;

import com.ritam.audit.service.AuditService;
import com.ritam.common.exception.BadRequestException;
import com.ritam.common.exception.ResourceNotFoundException;
import com.ritam.communication.entity.*;
import com.ritam.communication.repository.*;
import com.ritam.project.entity.Project;
import com.ritam.project.service.ProjectService;
import com.ritam.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class CommunicationService {

    private static final Set<String> TERMINAL_OR_DISPATCHED = Set.of("DISPATCHED", "ACKNOWLEDGED", "RESPONSE_RECEIVED", "CLOSED");

    private final ProjectService projectService;
    private final DepartmentRepository departmentRepository;
    private final DepartmentOfficerRepository officerRepository;
    private final DepartmentalCommunicationRepository communicationRepository;
    private final CommunicationDeliveryLogRepository deliveryLogRepository;
    private final NotificationEventRepository notificationRepository;
    private final TenantContext tenantContext;
    private final AuditService auditService;

    @Transactional
    public Department createDepartment(String name, String code, String category, String email) {
        UUID orgId = tenantContext.currentOrganizationId();
        return departmentRepository.save(Department.builder()
                .organizationId(orgId)
                .name(name)
                .departmentCode(code)
                .category(category != null ? category : "ENVIRONMENTAL_AUTHORITY")
                .officialEmail(email)
                .isActive(true)
                .build());
    }

    @Transactional(readOnly = true)
    public List<Department> listDepartments() {
        if (tenantContext.isElevatedAuthority()) {
            return departmentRepository.findAll();
        }
        return departmentRepository.findByOrganizationIdOrderByNameAsc(tenantContext.currentOrganizationId());
    }

    @Transactional
    public DepartmentOfficer addOfficer(UUID departmentId, String fullName, String designation, String email, boolean canApprove) {
        Department dept = departmentRepository.findById(departmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Department not found"));
        tenantContext.assertOrganizationAccess(dept.getOrganizationId());
        return officerRepository.save(DepartmentOfficer.builder()
                .departmentId(departmentId)
                .organizationId(dept.getOrganizationId())
                .fullName(fullName)
                .designation(designation)
                .officialEmail(email)
                .canApprove(canApprove)
                .isActive(true)
                .build());
    }

    @Transactional(readOnly = true)
    public List<DepartmentOfficer> listOfficers(UUID departmentId) {
        Department dept = departmentRepository.findById(departmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Department not found"));
        tenantContext.assertOrganizationAccess(dept.getOrganizationId());
        return officerRepository.findByDepartmentIdOrderByFullNameAsc(departmentId);
    }

    @Transactional
    public DepartmentalCommunication createDraft(
            UUID projectId,
            UUID departmentId,
            UUID officerId,
            UUID attachedReportId,
            String letterType,
            String subject,
            String messageBody,
            List<String> evidenceRefs,
            boolean statutoryNotice
    ) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        Department dept = departmentRepository.findById(departmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Department not found"));
        tenantContext.assertOrganizationAccess(dept.getOrganizationId());

        String refNo = "RITAM-" + OffsetDateTime.now().getYear() + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        DepartmentalCommunication saved = communicationRepository.save(DepartmentalCommunication.builder()
                .projectId(projectId)
                .organizationId(project.getOrganizationId())
                .departmentId(departmentId)
                .recipientOfficerId(officerId)
                .attachedReportId(attachedReportId)
                .referenceNumber(refNo)
                .letterType(letterType != null ? letterType : "MONITORING_REPORT")
                .subject(subject)
                .messageBody(messageBody)
                .supportingEvidenceRefsJson(evidenceRefs)
                .statutoryNoticeFlag(statutoryNotice)
                .status("DRAFT")
                .createdBy(tenantContext.currentUserId())
                .build());

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "COMMUNICATION_DRAFTED", "DepartmentalCommunication", saved.getId().toString(),
                Map.of("reference_number", refNo, "department_id", departmentId.toString()));
        return saved;
    }

    @Transactional
    public DepartmentalCommunication submit(UUID id) {
        DepartmentalCommunication comm = getCommunicationAuthorized(id);
        if (TERMINAL_OR_DISPATCHED.contains(comm.getStatus())) {
            throw new BadRequestException("Cannot resubmit communication in status " + comm.getStatus());
        }
        comm.setStatus("PENDING_APPROVAL");
        return communicationRepository.save(comm);
    }

    @Transactional
    public DepartmentalCommunication approve(UUID id) {
        DepartmentalCommunication comm = getCommunicationAuthorized(id);
        if (TERMINAL_OR_DISPATCHED.contains(comm.getStatus())) {
            throw new BadRequestException("Cannot re-approve communication in status " + comm.getStatus());
        }
        comm.setStatus("APPROVED");
        comm.setApprovedBy(tenantContext.currentUserId());
        comm.setApprovedAt(OffsetDateTime.now());
        communicationRepository.save(comm);
        auditService.record(tenantContext.currentUserId(), comm.getOrganizationId(),
                "COMMUNICATION_APPROVED", "DepartmentalCommunication", id.toString(),
                Map.of("reference_number", comm.getReferenceNumber()));
        return comm;
    }

    @Transactional
    public DepartmentalCommunication dispatch(UUID id) {
        DepartmentalCommunication comm = getCommunicationAuthorized(id);
        if (TERMINAL_OR_DISPATCHED.contains(comm.getStatus())) {
            throw new BadRequestException("Communication cannot be re-dispatched from status " + comm.getStatus());
        }
        if (!"APPROVED".equals(comm.getStatus())) {
            throw new BadRequestException("Communication must be APPROVED by authority before dispatch");
        }
        comm.setStatus("DISPATCHED");
        comm.setDispatchedAt(OffsetDateTime.now());
        communicationRepository.save(comm);

        // Channel abstraction: In-app notification + official letter channel
        deliveryLogRepository.save(CommunicationDeliveryLog.builder()
                .communicationId(id)
                .channel("IN_APP")
                .deliveryStatus("DISPATCHED_IN_APP")
                .providerMessage("Dispatched to in-app notification centre")
                .build());
        deliveryLogRepository.save(CommunicationDeliveryLog.builder()
                .communicationId(id)
                .channel("OFFICIAL_LETTER_PDF")
                .deliveryStatus("READY")
                .providerMessage("Downloadable PDF letter generated for reference " + comm.getReferenceNumber())
                .build());

        createNotificationIfAbsent(
                comm.getProjectId(),
                comm.getOrganizationId(),
                "DEPARTMENTAL_COMMUNICATION_DISPATCHED",
                "Dispatched: " + comm.getSubject(),
                "Reference " + comm.getReferenceNumber() + " dispatched.",
                "DepartmentalCommunication",
                comm.getId().toString()
        );

        auditService.record(tenantContext.currentUserId(), comm.getOrganizationId(),
                "COMMUNICATION_DISPATCHED", "DepartmentalCommunication", id.toString(),
                Map.of("reference_number", comm.getReferenceNumber()));
        return comm;
    }

    @Transactional
    public DepartmentalCommunication acknowledge(UUID id, String responseText) {
        DepartmentalCommunication comm = getCommunicationAuthorized(id);
        comm.setAcknowledgedBy(tenantContext.currentUserId());
        comm.setAcknowledgedAt(OffsetDateTime.now());
        if (responseText != null && !responseText.isBlank()) {
            comm.setResponseText(responseText);
            comm.setStatus("RESPONSE_RECEIVED");
        } else {
            comm.setStatus("ACKNOWLEDGED");
        }
        return communicationRepository.save(comm);
    }

    @Transactional(readOnly = true)
    public List<DepartmentalCommunication> listCommunications(UUID projectId) {
        if (projectId != null) {
            projectService.getProjectEntityAuthorized(projectId);
            return communicationRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        }
        if (tenantContext.isElevatedAuthority()) {
            return communicationRepository.findAll();
        }
        return communicationRepository.findByOrganizationIdOrderByCreatedAtDesc(tenantContext.currentOrganizationId());
    }

    @Transactional(readOnly = true)
    public byte[] generateOfficialLetterPdf(UUID communicationId) {
        DepartmentalCommunication comm = getCommunicationAuthorized(communicationId);
        Project project = projectService.getProjectEntityAuthorized(comm.getProjectId());
        Department dept = departmentRepository.findById(comm.getDepartmentId()).orElse(null);

        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);

            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                float y = 780f;
                String[] lines = {
                        "RITAM OFFICIAL DEPARTMENTAL CORRESPONDENCE",
                        "Reference No: " + comm.getReferenceNumber() + " | Status: " + comm.getStatus(),
                        "Issue Date: " + OffsetDateTime.now(),
                        "To: " + (dept != null ? dept.getName() : comm.getDepartmentId().toString()),
                        "Project: " + project.getName() + " (" + project.getId() + ")",
                        "Letter Type: " + comm.getLetterType() + (Boolean.TRUE.equals(comm.getStatutoryNoticeFlag()) ? " [STATUTORY]" : ""),
                        "Subject: " + comm.getSubject(),
                        "------------------------------------------------------------------",
                        comm.getMessageBody()
                };
                for (int i = 0; i < lines.length; i++) {
                    cs.beginText();
                    cs.setFont(i == 0 ? bold : regular, i == 0 ? 14 : 10);
                    cs.newLineAtOffset(50, y);
                    String clean = (lines[i] == null ? "" : lines[i]).replaceAll("[^\\x20-\\x7E]", " ");
                    cs.showText(clean.length() > 95 ? clean.substring(0, 95) + "..." : clean);
                    cs.endText();
                    y -= (i == 0 ? 28 : 18);
                }
            }
            doc.save(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to generate official letter PDF", ex);
        }
    }

    @Transactional
    public NotificationEvent createNotificationIfAbsent(
            UUID projectId,
            UUID organizationId,
            String category,
            String title,
            String message,
            String sourceEntityType,
            String sourceEntityId
    ) {
        String dedupKey = projectId + ":" + category + ":" + sourceEntityId;
        return notificationRepository.findFirstByProjectIdAndDedupKey(projectId, dedupKey)
                .orElseGet(() -> notificationRepository.save(NotificationEvent.builder()
                        .projectId(projectId)
                        .organizationId(organizationId)
                        .category(category)
                        .title(title)
                        .message(message)
                        .sourceEntityType(sourceEntityType)
                        .sourceEntityId(sourceEntityId)
                        .dedupKey(dedupKey)
                        .isRead(false)
                        .build()));
    }

    @Transactional(readOnly = true)
    public List<NotificationEvent> listNotifications(UUID projectId) {
        if (projectId != null) {
            projectService.getProjectEntityAuthorized(projectId);
            return notificationRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        }
        if (tenantContext.isElevatedAuthority()) {
            return notificationRepository.findAll();
        }
        return notificationRepository.findByOrganizationIdOrderByCreatedAtDesc(tenantContext.currentOrganizationId());
    }

    private DepartmentalCommunication getCommunicationAuthorized(UUID id) {
        DepartmentalCommunication comm = communicationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Communication not found"));
        tenantContext.assertOrganizationAccess(comm.getOrganizationId());
        return comm;
    }
}
