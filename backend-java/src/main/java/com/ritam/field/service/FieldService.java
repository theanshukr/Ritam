package com.ritam.field.service;

import com.ritam.audit.service.AuditService;
import com.ritam.common.exception.BadRequestException;
import com.ritam.common.exception.ResourceNotFoundException;
import com.ritam.common.util.GeoJsonUtil;
import com.ritam.evidence.dto.EvidenceDtos.EvidenceResponse;
import com.ritam.evidence.service.EvidenceService;
import com.ritam.mitigation.entity.ActionStatus;
import com.ritam.mitigation.entity.MitigationAction;
import com.ritam.mitigation.repository.MitigationActionRepository;
import com.ritam.project.entity.Project;
import com.ritam.project.service.ProjectService;
import com.ritam.security.TenantContext;
import com.ritam.tree.dto.TreeDtos.TreeResponse;
import com.ritam.tree.entity.TreeIdentity;
import com.ritam.tree.entity.TreeStatus;
import com.ritam.tree.entity.TreeVerificationHistory;
import com.ritam.tree.repository.TreeIdentityRepository;
import com.ritam.tree.repository.TreeVerificationHistoryRepository;
import com.ritam.tree.service.TreeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class FieldService {

    private final TreeIdentityRepository treeRepository;
    private final TreeVerificationHistoryRepository historyRepository;
    private final MitigationActionRepository mitigationActionRepository;
    private final ProjectService projectService;
    private final EvidenceService evidenceService;
    private final TreeService treeService;
    private final TenantContext tenantContext;
    private final AuditService auditService;

    @Transactional
    public Map<String, Object> recordTree(
            String treeTag,
            UUID projectId,
            UUID mitigationActionId,
            String species,
            double lat,
            double lng,
            String healthObservations,
            MultipartFile file) {

        if (treeRepository.findByTreeTag(treeTag).isPresent()) {
            throw new BadRequestException("Tree tag already recorded: " + treeTag);
        }

        Project project = projectService.getProjectEntityAuthorized(projectId);

        MitigationAction action;
        if (mitigationActionId != null) {
            action = mitigationActionRepository.findById(mitigationActionId)
                    .orElseThrow(() -> new ResourceNotFoundException("Mitigation action not found: " + mitigationActionId));
            if (!action.getProjectId().equals(project.getId())) {
                throw new BadRequestException("Mitigation action does not belong to project " + project.getId());
            }
        } else {
            List<MitigationAction> existing = mitigationActionRepository.findByProjectIdOrderByCreatedAtDesc(project.getId());
            if (!existing.isEmpty()) {
                action = existing.get(0);
            } else {
                action = mitigationActionRepository.save(MitigationAction.builder()
                        .projectId(project.getId())
                        .actionType("Field Plantation")
                        .targetQuantity(1)
                        .status(ActionStatus.IN_PROGRESS)
                        .deadline(OffsetDateTime.now().plusDays(90))
                        .build());
            }
        }

        EvidenceResponse evidence = evidenceService.upload(
                project.getId(),
                action.getObligationId(),
                "TreeIdentity",
                treeTag,
                "FIELD_PHOTO",
                "TREE_VERIFICATION",
                lat,
                lng,
                file
        );

        TreeIdentity tree = treeRepository.save(TreeIdentity.builder()
                .treeTag(treeTag)
                .projectId(project.getId())
                .mitigationActionId(action.getId())
                .species(species)
                .status(TreeStatus.HEALTHY)
                .location(GeoJsonUtil.createPoint(lng, lat))
                .plantationDate(LocalDate.now())
                .photoUrl(evidence.url())
                .verificationStatus("PENDING")
                .healthObservations(healthObservations)
                .survivalStatus("ALIVE")
                .build());

        action.setCompletedQuantity((action.getCompletedQuantity() != null ? action.getCompletedQuantity() : 0) + 1);
        mitigationActionRepository.save(action);

        historyRepository.save(TreeVerificationHistory.builder()
                .treeId(tree.getId())
                .verifiedBy(tenantContext.currentUserId())
                .verificationStatus("RECORDED")
                .survivalStatus("ALIVE")
                .healthObservations(healthObservations)
                .evidenceRecordId(evidence.id())
                .build());

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "FIELD_TREE_RECORDED", "TreeIdentity", tree.getId().toString(),
                Map.of("tree_tag", treeTag, "file_hash_sha256", evidence.fileHashSha256()));

        return Map.of(
                "message", "Record saved successfully",
                "tree_id", tree.getId(),
                "tree_tag", tree.getTreeTag(),
                "evidence_id", evidence.id(),
                "file_hash_sha256", evidence.fileHashSha256(),
                "url", evidence.url()
        );
    }

    @Transactional
    public TreeResponse verifyTreeByTag(String tag, TreeStatus status, String survivalStatus, String observations) {
        TreeIdentity tree = treeRepository.findByTreeTag(tag)
                .orElseThrow(() -> new ResourceNotFoundException("Tree not found with tag: " + tag));

        Project project = tree.getProjectId() != null
                ? projectService.getProjectEntityAuthorized(tree.getProjectId())
                : null;

        TreeStatus resolvedStatus = status != null ? status : TreeStatus.HEALTHY;
        String resolvedSurvival = (survivalStatus != null && !survivalStatus.isBlank())
                ? survivalStatus
                : (resolvedStatus == TreeStatus.DEAD || resolvedStatus == TreeStatus.MISSING ? "DEAD" : "ALIVE");

        boolean wasVerified = "VERIFIED".equalsIgnoreCase(tree.getVerificationStatus());
        tree.setStatus(resolvedStatus);
        tree.setSurvivalStatus(resolvedSurvival);
        tree.setVerificationStatus("VERIFIED");
        tree.setLastVerified(OffsetDateTime.now());
        if (observations != null) {
            tree.setHealthObservations(observations);
        }
        tree = treeRepository.save(tree);

        if (!wasVerified) {
            mitigationActionRepository.findById(tree.getMitigationActionId()).ifPresent(action -> {
                action.setVerifiedQuantity((action.getVerifiedQuantity() != null ? action.getVerifiedQuantity() : 0) + 1);
                if ("ALIVE".equalsIgnoreCase(resolvedSurvival)) {
                    action.setSurvivingQuantity((action.getSurvivingQuantity() != null ? action.getSurvivingQuantity() : 0) + 1);
                }
                mitigationActionRepository.save(action);
            });
        }

        historyRepository.save(TreeVerificationHistory.builder()
                .treeId(tree.getId())
                .verifiedBy(tenantContext.currentUserId())
                .verificationStatus("VERIFIED")
                .survivalStatus(resolvedSurvival)
                .healthObservations(observations)
                .build());

        if (project != null) {
            auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                    "FIELD_TREE_VERIFIED", "TreeIdentity", tree.getId().toString(),
                    Map.of("tree_tag", tag, "status", resolvedStatus.name(), "survival_status", resolvedSurvival));
        }

        return treeService.toResponse(tree);
    }

    @Transactional(readOnly = true)
    public List<TreeResponse> listFieldRecords(UUID projectId) {
        return treeService.listTrees(projectId);
    }

    @Transactional(readOnly = true)
    public TreeResponse getFieldRecord(UUID id) {
        return treeService.getTree(id);
    }
}
