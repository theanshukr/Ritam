package com.ritam.tree.service;

import com.ritam.audit.service.AuditService;
import com.ritam.common.exception.BadRequestException;
import com.ritam.common.exception.ResourceNotFoundException;
import com.ritam.common.util.GeoJsonUtil;
import com.ritam.mitigation.entity.MitigationAction;
import com.ritam.mitigation.repository.MitigationActionRepository;
import com.ritam.project.entity.Project;
import com.ritam.project.service.ProjectService;
import com.ritam.security.TenantContext;
import com.ritam.tree.dto.TreeDtos.*;
import com.ritam.tree.entity.TreeIdentity;
import com.ritam.tree.entity.TreeStatus;
import com.ritam.tree.repository.TreeIdentityRepository;
import com.ritam.tree.repository.TreeVerificationHistoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TreeService {

    private final TreeIdentityRepository treeRepository;
    private final TreeVerificationHistoryRepository historyRepository;
    private final MitigationActionRepository mitigationActionRepository;
    private final ProjectService projectService;
    private final TenantContext tenantContext;
    private final AuditService auditService;

    @Transactional
    public TreeResponse createTree(TreeCreateRequest req) {
        if (treeRepository.findByTreeTag(req.treeTag()).isPresent()) {
            throw new BadRequestException("Tree tag already exists: " + req.treeTag());
        }
        Project project = projectService.getProjectEntityAuthorized(req.projectId());
        MitigationAction action = mitigationActionRepository.findById(req.mitigationActionId())
                .orElseThrow(() -> new ResourceNotFoundException("Mitigation action not found: " + req.mitigationActionId()));
        if (!action.getProjectId().equals(project.getId())) {
            throw new BadRequestException("Mitigation action does not belong to project " + project.getId());
        }

        TreeIdentity tree = treeRepository.save(TreeIdentity.builder()
                .treeTag(req.treeTag())
                .projectId(project.getId())
                .mitigationActionId(action.getId())
                .species(req.species())
                .status(TreeStatus.HEALTHY)
                .location(GeoJsonUtil.createPoint(req.lng(), req.lat()))
                .plantationDate(req.plantationDate())
                .healthObservations(req.healthObservations())
                .verificationStatus("PENDING")
                .survivalStatus("ALIVE")
                .build());

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "TREE_CREATED", "TreeIdentity", tree.getId().toString(),
                Map.of("tree_tag", tree.getTreeTag(), "species", tree.getSpecies()));

        return toResponse(tree);
    }

    @Transactional(readOnly = true)
    public List<TreeResponse> listTrees(UUID projectId) {
        List<TreeIdentity> list;
        if (projectId != null) {
            projectService.getProjectEntityAuthorized(projectId);
            list = treeRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        } else if (tenantContext.isElevatedAuthority()) {
            list = treeRepository.findAll();
        } else {
            list = treeRepository.findAllByOrganizationId(tenantContext.currentOrganizationId());
        }
        return list.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public TreeResponse getTree(UUID id) {
        TreeIdentity tree = treeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Tree not found: " + id));
        if (tree.getProjectId() != null) {
            projectService.getProjectEntityAuthorized(tree.getProjectId());
        }
        return toResponse(tree);
    }

    @Transactional(readOnly = true)
    public List<TreeVerificationHistoryResponse> getHistory(UUID id) {
        getTree(id);
        return historyRepository.findByTreeIdOrderByVerifiedAtDesc(id).stream()
                .map(h -> new TreeVerificationHistoryResponse(
                        h.getId(), h.getTreeId(), h.getVerifiedBy(), h.getVerificationStatus(),
                        h.getSurvivalStatus(), h.getHealthObservations(), h.getEvidenceRecordId(), h.getVerifiedAt()
                ))
                .toList();
    }

    @Transactional
    public TreeResponse updateTree(UUID id, TreeUpdateRequest req) {
        TreeIdentity tree = treeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Tree not found: " + id));
        Project project = tree.getProjectId() != null
                ? projectService.getProjectEntityAuthorized(tree.getProjectId())
                : null;

        if (req.species() != null) tree.setSpecies(req.species());
        if (req.status() != null) tree.setStatus(req.status());
        if (req.healthObservations() != null) tree.setHealthObservations(req.healthObservations());
        if (req.survivalStatus() != null) tree.setSurvivalStatus(req.survivalStatus());
        if (req.verificationStatus() != null) tree.setVerificationStatus(req.verificationStatus());

        tree = treeRepository.save(tree);
        if (project != null) {
            auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                    "TREE_UPDATED", "TreeIdentity", tree.getId().toString(),
                    Map.of("status", tree.getStatus().name()));
        }
        return toResponse(tree);
    }

    public TreeResponse toResponse(TreeIdentity t) {
        return new TreeResponse(
                t.getId(), t.getTreeTag(), t.getProjectId(), t.getMitigationActionId(),
                t.getSpecies(), t.getStatus(), GeoJsonUtil.toGeoJson(t.getLocation()),
                t.getPlantationDate(), t.getPhotoUrl(), t.getVerificationStatus(),
                t.getHealthObservations(), t.getSurvivalStatus(), t.getLastVerified(), t.getCreatedAt()
        );
    }
}
