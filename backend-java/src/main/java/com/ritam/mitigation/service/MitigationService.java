package com.ritam.mitigation.service;

import com.ritam.audit.service.AuditService;
import com.ritam.common.exception.ResourceNotFoundException;
import com.ritam.common.util.GeoJsonUtil;
import com.ritam.mitigation.dto.MitigationDtos.*;
import com.ritam.mitigation.entity.ActionStatus;
import com.ritam.mitigation.entity.MitigationAction;
import com.ritam.mitigation.repository.MitigationActionRepository;
import com.ritam.project.entity.Project;
import com.ritam.project.service.ProjectService;
import com.ritam.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.locationtech.jts.geom.Polygon;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MitigationService {

    private final MitigationActionRepository actionRepository;
    private final ProjectService projectService;
    private final TenantContext tenantContext;
    private final AuditService auditService;

    @Transactional
    public ActionResponse create(ActionCreateRequest req) {
        Project project = projectService.getProjectEntityAuthorized(req.projectId());
        Polygon poly = req.location() != null ? GeoJsonUtil.parsePolygon(req.location()) : null;

        MitigationAction action = actionRepository.save(MitigationAction.builder()
                .projectId(project.getId())
                .obligationId(req.obligationId())
                .changeEventId(req.changeEventId())
                .responsibleOfficerId(req.responsibleOfficerId())
                .actionType(req.actionType())
                .targetQuantity(req.targetQuantity())
                .location(poly)
                .status(ActionStatus.PLANNED)
                .deadline(req.deadline() != null ? req.deadline() : OffsetDateTime.now().plusDays(90))
                .build());

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "MITIGATION_ACTION_CREATED", "MitigationAction", action.getId().toString(),
                Map.of("action_type", action.getActionType(), "target_quantity", action.getTargetQuantity()));

        return toResponse(action);
    }

    @Transactional(readOnly = true)
    public List<ActionResponse> list(UUID projectId) {
        List<MitigationAction> actions;
        if (projectId != null) {
            projectService.getProjectEntityAuthorized(projectId);
            actions = actionRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        } else if (tenantContext.isElevatedAuthority()) {
            actions = actionRepository.findAll();
        } else {
            actions = actionRepository.findAllByOrganizationId(tenantContext.currentOrganizationId());
        }
        return actions.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public ActionResponse get(UUID id) {
        MitigationAction action = actionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Mitigation action not found: " + id));
        projectService.getProjectEntityAuthorized(action.getProjectId());
        return toResponse(action);
    }

    @Transactional
    public ActionResponse update(UUID id, ActionUpdateRequest req) {
        MitigationAction action = actionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Mitigation action not found: " + id));
        Project project = projectService.getProjectEntityAuthorized(action.getProjectId());

        if (req.completedQuantity() != null) action.setCompletedQuantity(req.completedQuantity());
        if (req.verifiedQuantity() != null) action.setVerifiedQuantity(req.verifiedQuantity());
        if (req.survivingQuantity() != null) action.setSurvivingQuantity(req.survivingQuantity());
        if (req.responsibleOfficerId() != null) action.setResponsibleOfficerId(req.responsibleOfficerId());
        if (req.deadline() != null) action.setDeadline(req.deadline());
        if (req.status() != null) {
            action.setStatus(req.status());
        } else if (action.getTargetQuantity() != null && action.getTargetQuantity() > 0
                && action.getVerifiedQuantity() != null && action.getVerifiedQuantity() >= action.getTargetQuantity()) {
            action.setStatus(ActionStatus.VERIFIED);
        }

        action = actionRepository.save(action);

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "MITIGATION_ACTION_UPDATED", "MitigationAction", action.getId().toString(),
                Map.of("status", action.getStatus().name(), "verified_quantity", action.getVerifiedQuantity()));

        return toResponse(action);
    }

    private ActionResponse toResponse(MitigationAction a) {
        return new ActionResponse(
                a.getId(), a.getProjectId(), a.getObligationId(), a.getChangeEventId(),
                a.getResponsibleOfficerId(), a.getActionType(), a.getTargetQuantity(),
                a.getCompletedQuantity(), a.getVerifiedQuantity(), a.getSurvivingQuantity(),
                GeoJsonUtil.toGeoJson(a.getLocation()), a.getStatus(), a.getDeadline(),
                a.getCreatedAt(), a.getUpdatedAt()
        );
    }
}
