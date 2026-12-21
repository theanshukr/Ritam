package com.ritam.obligation.service;

import com.ritam.audit.service.AuditService;
import com.ritam.common.exception.ResourceNotFoundException;
import com.ritam.common.util.GeoJsonUtil;
import com.ritam.obligation.dto.ObligationDtos.*;
import com.ritam.obligation.entity.EnvironmentalObligation;
import com.ritam.obligation.entity.ObligationCategory;
import com.ritam.obligation.entity.ObligationStatus;
import com.ritam.obligation.repository.EnvironmentalObligationRepository;
import com.ritam.project.entity.Project;
import com.ritam.project.service.ProjectService;
import com.ritam.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.locationtech.jts.geom.MultiPolygon;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ObligationService {

    private final EnvironmentalObligationRepository obligationRepository;
    private final ProjectService projectService;
    private final TenantContext tenantContext;
    private final AuditService auditService;

    @Transactional
    public ObligationResponse createObligation(ObligationCreateRequest req) {
        Project project = projectService.getProjectEntityAuthorized(req.projectId());
        MultiPolygon area = req.applicableArea() != null
                ? GeoJsonUtil.parseMultiPolygon(req.applicableArea())
                : project.getBoundary();

        Map<String, Object> criteria = req.complianceCriteria() != null
                ? req.complianceCriteria()
                : defaultCriteriaForCategory(req.category());

        EnvironmentalObligation obligation = obligationRepository.save(EnvironmentalObligation.builder()
                .projectId(project.getId())
                .organizationId(project.getOrganizationId())
                .category(req.category())
                .description(req.description())
                .requiredTarget(req.requiredTarget())
                .targetUnit(req.targetUnit() != null ? req.targetUnit() : defaultUnitForCategory(req.category()))
                .applicableArea(area)
                .deadline(req.deadline())
                .verificationFrequencyDays(req.verificationFrequencyDays() != null ? req.verificationFrequencyDays() : 90)
                .complianceCriteriaJson(criteria)
                .status(ObligationStatus.PENDING)
                .supportingDocuments(req.supportingDocuments())
                .build());

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "OBLIGATION_CREATED", "EnvironmentalObligation", obligation.getId().toString(),
                Map.of("project_id", project.getId().toString(), "category", req.category().name()));

        return toResponse(obligation);
    }

    @Transactional(readOnly = true)
    public List<ObligationResponse> listObligations() {
        List<EnvironmentalObligation> list = tenantContext.isElevatedAuthority()
                ? obligationRepository.findAll()
                : obligationRepository.findByOrganizationIdOrderByCreatedAtDesc(tenantContext.currentOrganizationId());
        return list.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public ObligationResponse getObligation(UUID id) {
        EnvironmentalObligation o = getEntityAuthorized(id);
        return toResponse(o);
    }

    @Transactional(readOnly = true)
    public EnvironmentalObligation getEntityAuthorized(UUID id) {
        EnvironmentalObligation o = obligationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Obligation not found: " + id));
        tenantContext.assertOrganizationAccess(o.getOrganizationId());
        return o;
    }

    @Transactional(readOnly = true)
    public List<ObligationResponse> listByProject(UUID projectId) {
        projectService.getProjectEntityAuthorized(projectId);
        return obligationRepository.findByProjectIdOrderByCreatedAtDesc(projectId)
                .stream().map(this::toResponse).toList();
    }

    @Transactional
    public ObligationResponse updateObligation(UUID id, ObligationUpdateRequest req) {
        EnvironmentalObligation o = getEntityAuthorized(id);
        if (req.category() != null) o.setCategory(req.category());
        if (req.description() != null) o.setDescription(req.description());
        if (req.requiredTarget() != null) o.setRequiredTarget(req.requiredTarget());
        if (req.targetUnit() != null) o.setTargetUnit(req.targetUnit());
        if (req.applicableArea() != null) o.setApplicableArea(GeoJsonUtil.parseMultiPolygon(req.applicableArea()));
        if (req.deadline() != null) o.setDeadline(req.deadline());
        if (req.verificationFrequencyDays() != null) o.setVerificationFrequencyDays(req.verificationFrequencyDays());
        if (req.complianceCriteria() != null) o.setComplianceCriteriaJson(req.complianceCriteria());
        if (req.supportingDocuments() != null) o.setSupportingDocuments(req.supportingDocuments());

        o = obligationRepository.save(o);
        auditService.record(tenantContext.currentUserId(), o.getOrganizationId(),
                "OBLIGATION_UPDATED", "EnvironmentalObligation", o.getId().toString(),
                Map.of("category", o.getCategory().name()));
        return toResponse(o);
    }

    @Transactional
    public ObligationResponse updateStatus(UUID id, ObligationStatus status) {
        EnvironmentalObligation o = getEntityAuthorized(id);
        o.setStatus(status);
        o = obligationRepository.save(o);
        auditService.record(tenantContext.currentUserId(), o.getOrganizationId(),
                "OBLIGATION_STATUS_CHANGED", "EnvironmentalObligation", o.getId().toString(),
                Map.of("status", status.name()));
        return toResponse(o);
    }

    private Map<String, Object> defaultCriteriaForCategory(ObligationCategory category) {
        return switch (category) {
            case TREE_PLANTATION, COMPENSATORY_AFFORESTATION, TREE_SURVIVAL -> Map.of(
                    "source", "MoEFCC Compensatory Afforestation Guidelines",
                    "min_verification_rate_pct", 80.0,
                    "min_survival_rate_pct", 70.0,
                    "requires_field_verification", true,
                    "requires_spatial_evidence", true
            );
            case VEGETATION_CONSERVATION, LAND_RESTORATION -> Map.of(
                    "source", "NDVI Spectral Monitoring Threshold",
                    "max_ndvi_loss_delta", -0.15,
                    "requires_spatial_evidence", true,
                    "requires_field_verification", true
            );
            default -> Map.of(
                    "source", "Regulatory Clearance Condition",
                    "requires_field_verification", true,
                    "requires_spatial_evidence", true
            );
        };
    }

    private String defaultUnitForCategory(ObligationCategory category) {
        return switch (category) {
            case TREE_PLANTATION, COMPENSATORY_AFFORESTATION, TREE_SURVIVAL -> "TREES";
            case VEGETATION_CONSERVATION, LAND_RESTORATION -> "HECTARES";
            case WATER_CONSERVATION -> "KL";
            default -> "UNITS";
        };
    }

    private ObligationResponse toResponse(EnvironmentalObligation o) {
        return new ObligationResponse(
                o.getId(),
                o.getProjectId(),
                o.getOrganizationId(),
                o.getCategory(),
                o.getDescription(),
                o.getRequiredTarget(),
                o.getTargetUnit(),
                GeoJsonUtil.toGeoJson(o.getApplicableArea()),
                o.getDeadline(),
                o.getVerificationFrequencyDays(),
                o.getComplianceCriteriaJson(),
                o.getStatus(),
                o.getSupportingDocuments(),
                o.getCreatedAt(),
                o.getUpdatedAt()
        );
    }
}
