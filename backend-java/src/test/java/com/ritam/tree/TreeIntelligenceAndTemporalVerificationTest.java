package com.ritam.tree;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ritam.common.util.GeoJsonUtil;
import com.ritam.evidence.entity.EvidenceRecord;
import com.ritam.evidence.repository.EvidenceRecordRepository;
import com.ritam.field.entity.VisionAnalysisJob;
import com.ritam.field.entity.VisionSegmentationResult;
import com.ritam.field.repository.VisionAnalysisJobRepository;
import com.ritam.field.repository.VisionSegmentationResultRepository;
import com.ritam.project.entity.Project;
import com.ritam.project.repository.ProjectRepository;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.MultiPolygon;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TreeIntelligenceAndTemporalVerificationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private EvidenceRecordRepository evidenceRepository;
    @Autowired private VisionAnalysisJobRepository visionJobRepository;
    @Autowired private VisionSegmentationResultRepository segmentationRepository;

    private String registerToken(String email, String role, String org) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"Password123!","full_name":"Tree User","role":"%s","organization_name":"%s"}
                                """.formatted(email, role, org)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("access_token").asText();
    }

    @Test
    void temporalVerificationSupportsT0T1T2MatchingHonestUncertaintyAndTenantIsolation() throws Exception {
        String sfx = UUID.randomUUID().toString().substring(0, 8);
        String authToken = registerToken("treeauth-" + sfx + "@ritam.gov.in", "AUTHORITY", "TreeOrgA-" + sfx);
        String rivalToken = registerToken("treerival-" + sfx + "@other.org", "DEVELOPER", "TreeOrgB-" + sfx);

        MvcResult projRes = mockMvc.perform(post("/api/v1/projects/")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Tree Verification Site %s","description":"T0/T1/T2 test",
                                "geojson_boundary":{"type":"Polygon","coordinates":[[[77.50,28.70],[77.54,28.70],[77.54,28.74],[77.50,28.74],[77.50,28.70]]]}}
                                """.formatted(sfx)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID projectId = UUID.fromString(objectMapper.readTree(projRes.getResponse().getContentAsString()).get("id").asText());
        Project project = projectRepository.findById(projectId).orElseThrow();

        EvidenceRecord ev = evidenceRepository.save(EvidenceRecord.builder()
                .projectId(projectId).organizationId(project.getOrganizationId())
                .evidenceType("UAV_ORTHOMOSAIC").fileName("ortho.tif").build());

        // Seed T0 job with 1 georeferenced crown polygon
        VisionAnalysisJob jobT0 = visionJobRepository.save(VisionAnalysisJob.builder()
                .evidenceRecordId(ev.getId()).projectId(projectId).organizationId(project.getOrganizationId())
                .detectorModelId("ritam-rtdetr-tree-v1").segmenterModelId("facebook/sam2.1-hiera-tiny")
                .georeferencingAvailable(true).treeCount(1).detectionCount(1).build());
        MultiPolygon crown1 = GeoJsonUtil.parseMultiPolygon(objectMapper.readTree(
                "{\"type\":\"Polygon\",\"coordinates\":[[[77.51000,28.71000],[77.51002,28.71000],[77.51002,28.71002],[77.51000,28.71002],[77.51000,28.71000]]]}"));
        segmentationRepository.save(VisionSegmentationResult.builder()
                .visionJobId(jobT0.getId()).evidenceRecordId(ev.getId())
                .promptIndex(0).areaPixels(400).areaPct(1.2).maskSource("SAM2_MASK").crownPolygon(crown1).build());

        // Seed T1 job with matching crown + 1 newly detected candidate
        VisionAnalysisJob jobT1 = visionJobRepository.save(VisionAnalysisJob.builder()
                .evidenceRecordId(ev.getId()).projectId(projectId).organizationId(project.getOrganizationId())
                .detectorModelId("ritam-rtdetr-tree-v1").segmenterModelId("facebook/sam2.1-hiera-tiny")
                .georeferencingAvailable(true).treeCount(2).detectionCount(2).build());
        MultiPolygon crown2 = GeoJsonUtil.parseMultiPolygon(objectMapper.readTree(
                "{\"type\":\"Polygon\",\"coordinates\":[[[77.52000,28.72000],[77.52002,28.72000],[77.52002,28.72002],[77.52000,28.72002],[77.52000,28.72000]]]}"));
        segmentationRepository.save(VisionSegmentationResult.builder()
                .visionJobId(jobT1.getId()).evidenceRecordId(ev.getId())
                .promptIndex(0).areaPixels(410).areaPct(1.2).maskSource("SAM2_MASK").crownPolygon(crown1).build());
        segmentationRepository.save(VisionSegmentationResult.builder()
                .visionJobId(jobT1.getId()).evidenceRecordId(ev.getId())
                .promptIndex(1).areaPixels(180).areaPct(0.5).maskSource("SAM2_MASK").crownPolygon(crown2).build());

        MvcResult s0Res = mockMvc.perform(post("/api/v1/projects/" + projectId + "/tree-verification/stages")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"observationStage":"T0_BASELINE","observationDate":"2026-01-10","imagerySource":"UAV_RGB","spatialResolutionM":0.03,"visionJobId":"%s"}
                                """.formatted(jobT0.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        String s0Id = objectMapper.readTree(s0Res.getResponse().getContentAsString()).get("id").asText();

        MvcResult s1Res = mockMvc.perform(post("/api/v1/projects/" + projectId + "/tree-verification/stages")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"observationStage":"T1_POST_PLANTATION","observationDate":"2026-06-15","imagerySource":"UAV_RGB","spatialResolutionM":0.03,"visionJobId":"%s"}
                                """.formatted(jobT1.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        String s1Id = objectMapper.readTree(s1Res.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/api/v1/projects/" + projectId + "/tree-verification/compare")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"baselineStageId":"%s","comparisonStageId":"%s","matchRadiusMeters":3.0}
                                """.formatted(s0Id, s1Id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verification_status").value("TEMPORAL_CANDIDATES_GENERATED"))
                .andExpect(jsonPath("$.summary.EXISTING_TREE").value(1))
                .andExpect(jsonPath("$.summary.NEWLY_DETECTED_CANDIDATE").value(1));

        // Low-resolution Sentinel-2 stage (>1m GSD) must return UNCERTAIN_OBSERVATION
        MvcResult s2LowRes = mockMvc.perform(post("/api/v1/projects/" + projectId + "/tree-verification/stages")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"observationStage":"T2_SURVIVAL","observationDate":"2026-12-01","imagerySource":"SENTINEL_2","spatialResolutionM":10.0}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String s2Id = objectMapper.readTree(s2LowRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/api/v1/projects/" + projectId + "/tree-verification/compare")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"baselineStageId":"%s","comparisonStageId":"%s"}
                                """.formatted(s1Id, s2Id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verification_status").value("UNCERTAIN_INSUFFICIENT_SPATIAL_BASIS"))
                .andExpect(jsonPath("$.summary.UNCERTAIN_OBSERVATION").value(1));

        // Tenant isolation
        mockMvc.perform(get("/api/v1/projects/" + projectId + "/tree-verification/matches")
                        .header("Authorization", "Bearer " + rivalToken))
                .andExpect(status().isForbidden());
    }
}
