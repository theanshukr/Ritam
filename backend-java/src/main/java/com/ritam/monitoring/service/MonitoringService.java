package com.ritam.monitoring.service;

import com.ritam.audit.service.AuditService;
import com.ritam.common.exception.BadRequestException;
import com.ritam.common.exception.ResourceNotFoundException;
import com.ritam.common.util.GeoJsonUtil;
import com.ritam.mitigation.entity.ActionStatus;
import com.ritam.mitigation.entity.MitigationAction;
import com.ritam.mitigation.repository.MitigationActionRepository;
import com.ritam.monitoring.dto.MonitoringDtos.*;
import com.ritam.monitoring.entity.ChangeEvent;
import com.ritam.monitoring.repository.ChangeEventRepository;
import com.ritam.project.entity.Project;
import com.ritam.project.service.ProjectService;
import com.ritam.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MonitoringService {

    private final ChangeEventRepository changeEventRepository;
    private final MitigationActionRepository mitigationActionRepository;
    private final ProjectService projectService;
    private final TenantContext tenantContext;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public List<ChangeEventResponse> listChangeEvents(UUID projectId) {
        List<ChangeEvent> events;
        if (projectId != null) {
            projectService.getProjectEntityAuthorized(projectId);
            events = changeEventRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        } else if (tenantContext.isElevatedAuthority()) {
            events = changeEventRepository.findAll();
        } else {
            events = changeEventRepository.findAllByOrganizationId(tenantContext.currentOrganizationId());
        }
        return events.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public ChangeEventResponse getChangeEvent(UUID id) {
        ChangeEvent event = changeEventRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Change event not found: " + id));
        projectService.getProjectEntityAuthorized(event.getProjectId());
        return toResponse(event);
    }

    @Transactional
    public ReviewResultResponse reviewChangeEvent(UUID id, ReviewDecisionRequest req) {
        ChangeEvent event = changeEventRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Change event not found: " + id));
        Project project = projectService.getProjectEntityAuthorized(event.getProjectId());

        String normalized = req.status().trim().toUpperCase();
        if (!"CONFIRMED".equals(normalized) && !"REJECTED".equals(normalized)) {
            throw new BadRequestException("Invalid status. Must be CONFIRMED or REJECTED");
        }

        event.setStatus(normalized);
        event.setReviewedBy(tenantContext.currentUserId());
        event.setReviewedAt(OffsetDateTime.now());
        changeEventRepository.save(event);

        UUID actionId = null;
        if ("CONFIRMED".equals(normalized)) {
            if (req.targetTrees() == null || req.targetTrees() <= 0) {
                throw new BadRequestException("target_trees must be provided and > 0 when confirming");
            }
            MitigationAction action = mitigationActionRepository.save(MitigationAction.builder()
                    .projectId(project.getId())
                    .obligationId(req.obligationId())
                    .changeEventId(event.getId())
                    .actionType("Restoration")
                    .targetQuantity(req.targetTrees())
                    .location(event.getLocation())
                    .status(ActionStatus.PLANNED)
                    .deadline(OffsetDateTime.now().plusDays(90))
                    .build());
            actionId = action.getId();
        }

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "CHANGE_EVENT_REVIEWED", "ChangeEvent", event.getId().toString(),
                Map.of("status", normalized, "mitigation_action_id", String.valueOf(actionId)));

        return new ReviewResultResponse("Review submitted successfully", normalized, actionId);
    }

    private ChangeEventResponse toResponse(ChangeEvent e) {
        return new ChangeEventResponse(
                e.getId(), e.getProjectId(), e.getIndicator(), e.getChangeType(),
                e.getSeverity(), e.getConfidence(), e.getStatus(),
                GeoJsonUtil.toGeoJson(e.getLocation()),
                e.getNdviDelta(), e.getBaselineDateFrom(), e.getBaselineDateTo(),
                e.getCurrentDateFrom(), e.getCurrentDateTo(), e.getEvidenceData(),
                e.getReviewedBy(), e.getReviewedAt(), e.getCreatedAt()
        );
    }
}
