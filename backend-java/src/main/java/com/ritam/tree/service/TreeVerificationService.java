package com.ritam.tree.service;

import com.ritam.audit.service.AuditService;
import com.ritam.common.exception.BadRequestException;
import com.ritam.common.exception.ResourceNotFoundException;
import com.ritam.field.entity.VisionAnalysisJob;
import com.ritam.field.entity.VisionSegmentationResult;
import com.ritam.field.repository.VisionAnalysisJobRepository;
import com.ritam.field.repository.VisionSegmentationResultRepository;
import com.ritam.project.entity.Project;
import com.ritam.project.service.ProjectService;
import com.ritam.security.TenantContext;
import com.ritam.tree.entity.TreeObservationStage;
import com.ritam.tree.entity.TreeTemporalMatch;
import com.ritam.tree.repository.TreeObservationStageRepository;
import com.ritam.tree.repository.TreeTemporalMatchRepository;
import lombok.RequiredArgsConstructor;
import org.locationtech.jts.geom.Geometry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

@Service
@RequiredArgsConstructor
public class TreeVerificationService {

    private static final double METERS_PER_DEGREE_APPROX = 111_320.0;
    private static final double DEFAULT_MATCH_RADIUS_M = 3.0;

    private final ProjectService projectService;
    private final TreeObservationStageRepository stageRepository;
    private final TreeTemporalMatchRepository matchRepository;
    private final VisionAnalysisJobRepository visionJobRepository;
    private final VisionSegmentationResultRepository segmentationRepository;
    private final TenantContext tenantContext;
    private final AuditService auditService;

    public record RegisterStageRequest(
            String observationStage,
            LocalDate observationDate,
            String imagerySource,
            Double spatialResolutionM,
            UUID evidenceRecordId,
            UUID visionJobId,
            String notes
    ) {}

    public record CompareStagesRequest(
            UUID baselineStageId,
            UUID comparisonStageId,
            Double matchRadiusMeters
    ) {}

    @Transactional
    public TreeObservationStage registerStage(UUID projectId, RegisterStageRequest req) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        if (req.observationStage() == null || req.observationDate() == null || req.imagerySource() == null) {
            throw new BadRequestException("observationStage, observationDate, and imagerySource are required.");
        }
        String normStage = req.observationStage().trim().toUpperCase();
        if (!Set.of("T0_BASELINE", "T1_POST_PLANTATION", "T2_SURVIVAL").contains(normStage)) {
            throw new BadRequestException("Invalid observationStage: must be T0_BASELINE, T1_POST_PLANTATION, or T2_SURVIVAL");
        }

        boolean georeferenced = false;
        int detectedTrees = 0;
        if (req.visionJobId() != null) {
            VisionAnalysisJob job = visionJobRepository.findById(req.visionJobId())
                    .orElseThrow(() -> new ResourceNotFoundException("Vision analysis job not found"));
            if (!job.getProjectId().equals(projectId)) {
                throw new BadRequestException("Vision job does not belong to project " + projectId);
            }
            georeferenced = Boolean.TRUE.equals(job.getGeoreferencingAvailable());
            detectedTrees = job.getTreeCount() != null ? job.getTreeCount() : 0;
        }

        TreeObservationStage saved = stageRepository.save(TreeObservationStage.builder()
                .projectId(projectId)
                .organizationId(project.getOrganizationId())
                .evidenceRecordId(req.evidenceRecordId())
                .visionJobId(req.visionJobId())
                .observationStage(normStage)
                .observationDate(req.observationDate())
                .imagerySource(req.imagerySource())
                .spatialResolutionM(req.spatialResolutionM())
                .georeferenced(georeferenced)
                .detectedTreeCount(detectedTrees)
                .notes(req.notes())
                .createdBy(tenantContext.currentUserId())
                .build());

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "TREE_STAGE_REGISTERED", "TreeObservationStage", saved.getId().toString(),
                Map.of("stage", normStage, "georeferenced", georeferenced, "tree_count", detectedTrees));
        return saved;
    }

    @Transactional(readOnly = true)
    public List<TreeObservationStage> listStages(UUID projectId) {
        projectService.getProjectEntityAuthorized(projectId);
        return stageRepository.findByProjectIdOrderByObservationDateAsc(projectId);
    }

    @Transactional
    public Map<String, Object> compareStages(UUID projectId, CompareStagesRequest req) {
        Project project = projectService.getProjectEntityAuthorized(projectId);
        TreeObservationStage baseStage = stageRepository.findById(req.baselineStageId())
                .filter(s -> s.getProjectId().equals(projectId))
                .orElseThrow(() -> new ResourceNotFoundException("Baseline observation stage not found"));
        TreeObservationStage compStage = stageRepository.findById(req.comparisonStageId())
                .filter(s -> s.getProjectId().equals(projectId))
                .orElseThrow(() -> new ResourceNotFoundException("Comparison observation stage not found"));

        if (!compStage.getObservationDate().isAfter(baseStage.getObservationDate())) {
            throw new BadRequestException("Comparison stage observationDate must be strictly after baseline stage observationDate.");
        }

        double matchRadiusM = req.matchRadiusMeters() != null ? req.matchRadiusMeters() : DEFAULT_MATCH_RADIUS_M;

        // If either stage lacks georeferencing or uses Sentinel-2 (>1m GSD), record honest UNCERTAIN_OBSERVATION
        boolean lowRes = (baseStage.getSpatialResolutionM() != null && baseStage.getSpatialResolutionM() > 1.0)
                || (compStage.getSpatialResolutionM() != null && compStage.getSpatialResolutionM() > 1.0);
        if (!Boolean.TRUE.equals(baseStage.getGeoreferenced()) || !Boolean.TRUE.equals(compStage.getGeoreferenced()) || lowRes) {
            TreeTemporalMatch uncertain = matchRepository.save(TreeTemporalMatch.builder()
                    .projectId(projectId)
                    .organizationId(project.getOrganizationId())
                    .baselineStageId(baseStage.getId())
                    .comparisonStageId(compStage.getId())
                    .classification("UNCERTAIN_OBSERVATION")
                    .uncertaintyReason(lowRes
                            ? "Imagery GSD > 1.0 m cannot reliably resolve individual saplings or crowns."
                            : "One or both stages lack georeferenced orthomosaic alignment.")
                    .verificationStatus("REQUIRES_FIELD_VERIFICATION")
                    .build());
            return Map.of(
                    "verification_status", "UNCERTAIN_INSUFFICIENT_SPATIAL_BASIS",
                    "matches", List.of(uncertain),
                    "summary", Map.of("UNCERTAIN_OBSERVATION", 1)
            );
        }

        List<Geometry> baseCrowns = loadCrowns(baseStage.getVisionJobId());
        List<Geometry> compCrowns = loadCrowns(compStage.getVisionJobId());

        Set<Integer> matchedBase = new HashSet<>();
        List<TreeTemporalMatch> savedMatches = new ArrayList<>();
        Map<String, Integer> counts = new LinkedHashMap<>();

        for (Geometry cg : compCrowns) {
            int bestIdx = -1;
            double bestDistM = Double.MAX_VALUE;
            for (int i = 0; i < baseCrowns.size(); i++) {
                if (matchedBase.contains(i)) continue; // Duplicate matching prevention
                double distM = baseCrowns.get(i).getCentroid().distance(cg.getCentroid()) * METERS_PER_DEGREE_APPROX;
                if (distM <= matchRadiusM && distM < bestDistM) {
                    bestDistM = distM;
                    bestIdx = i;
                }
            }
            if (bestIdx >= 0) {
                matchedBase.add(bestIdx);
                savedMatches.add(matchRepository.save(TreeTemporalMatch.builder()
                        .projectId(projectId)
                        .organizationId(project.getOrganizationId())
                        .baselineStageId(baseStage.getId())
                        .comparisonStageId(compStage.getId())
                        .classification("EXISTING_TREE")
                        .spatialDistanceM(Math.round(bestDistM * 100.0) / 100.0)
                        .crownGeometry(cg)
                        .verificationStatus("CANDIDATE_MATCH")
                        .build()));
                counts.merge("EXISTING_TREE", 1, Integer::sum);
            } else {
                savedMatches.add(matchRepository.save(TreeTemporalMatch.builder()
                        .projectId(projectId)
                        .organizationId(project.getOrganizationId())
                        .baselineStageId(baseStage.getId())
                        .comparisonStageId(compStage.getId())
                        .classification("NEWLY_DETECTED_CANDIDATE")
                        .crownGeometry(cg)
                        .uncertaintyReason("New crown candidate; requires field verification to distinguish plantation from missed baseline detection or seasonal/angle shift.")
                        .verificationStatus("PENDING_REVIEW")
                        .build()));
                counts.merge("NEWLY_DETECTED_CANDIDATE", 1, Integer::sum);
            }
        }

        for (int i = 0; i < baseCrowns.size(); i++) {
            if (!matchedBase.contains(i)) {
                String cls = "T2_SURVIVAL".equals(compStage.getObservationStage())
                        ? "POSSIBLE_DEAD_OR_REMOVED"
                        : "PREVIOUSLY_DETECTED_MISSING";
                savedMatches.add(matchRepository.save(TreeTemporalMatch.builder()
                        .projectId(projectId)
                        .organizationId(project.getOrganizationId())
                        .baselineStageId(baseStage.getId())
                        .comparisonStageId(compStage.getId())
                        .classification(cls)
                        .crownGeometry(baseCrowns.get(i))
                        .uncertaintyReason("Baseline crown not matched in comparison orthomosaic within " + matchRadiusM + " m.")
                        .verificationStatus("PENDING_REVIEW")
                        .build()));
                counts.merge(cls, 1, Integer::sum);
            }
        }

        auditService.record(tenantContext.currentUserId(), project.getOrganizationId(),
                "TREE_TEMPORAL_COMPARISON", "TreeObservationStage", compStage.getId().toString(),
                Map.of("matches", savedMatches.size(), "summary", counts));

        return Map.of(
                "verification_status", "TEMPORAL_CANDIDATES_GENERATED",
                "matches_count", savedMatches.size(),
                "summary", counts
        );
    }

    @Transactional(readOnly = true)
    public List<TreeTemporalMatch> listMatches(UUID projectId) {
        projectService.getProjectEntityAuthorized(projectId);
        return matchRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
    }

    private List<Geometry> loadCrowns(UUID visionJobId) {
        if (visionJobId == null) return List.of();
        return segmentationRepository.findByVisionJobIdOrderByPromptIndexAsc(visionJobId).stream()
                .map(VisionSegmentationResult::getCrownPolygon)
                .filter(Objects::nonNull)
                .toList();
    }
}
