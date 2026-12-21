package com.ritam.change;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ritam.baseline.entity.SpatialBaseline;
import com.ritam.baseline.entity.SpatialBaselineVersion;
import com.ritam.baseline.repository.SpatialBaselineRepository;
import com.ritam.baseline.repository.SpatialBaselineVersionRepository;
import com.ritam.change.service.EnvironmentalChangeService;
import com.ritam.common.util.GeoJsonUtil;
import com.ritam.geospatial.entity.ProjectGeometry;
import com.ritam.geospatial.entity.ProjectGeometryVersion;
import com.ritam.geospatial.repository.ProjectGeometryRepository;
import com.ritam.geospatial.repository.ProjectGeometryVersionRepository;
import com.ritam.project.entity.Project;
import com.ritam.project.repository.ProjectRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EnvironmentalChangeIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private ProjectGeometryRepository geometryRepository;
    @Autowired private ProjectGeometryVersionRepository geometryVersionRepository;
    @Autowired private SpatialBaselineRepository baselineRepository;
    @Autowired private SpatialBaselineVersionRepository baselineVersionRepository;

    private String authorityToken;
    private String orgBToken;
    private UUID projectAId;
    private SpatialBaseline approvedBaseline;
    private SpatialBaseline draftBaseline;

    private String registerToken(String email, String role, String org) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"Password123!","full_name":"User","role":"%s","organization_name":"%s"}
                                """.formatted(email, role, org)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("access_token").asText();
    }

    @BeforeEach
    void setup() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        authorityToken = registerToken("auth-" + suffix + "@ritam.gov.in", "AUTHORITY", "OrgA-" + suffix);
        orgBToken = registerToken("devb-" + suffix + "@ritam.org", "DEVELOPER", "OrgB-" + suffix);

        MvcResult projRes = mockMvc.perform(post("/api/v1/projects/")
                        .header("Authorization", "Bearer " + authorityToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Phase 5 Corridor %s","description":"Change Detection",
                                "geojson_boundary":{"type":"Polygon","coordinates":[[[77.50,28.70],[77.54,28.70],[77.54,28.74],[77.50,28.74],[77.50,28.70]]]}}
                                """.formatted(suffix)))
                .andExpect(status().isCreated())
                .andReturn();
        projectAId = UUID.fromString(objectMapper.readTree(projRes.getResponse().getContentAsString()).get("id").asText());
        Project projectA = projectRepository.findById(projectAId).orElseThrow();

        var polyJson = objectMapper.readTree("{\"type\":\"Polygon\",\"coordinates\":[[[77.50,28.70],[77.54,28.70],[77.54,28.74],[77.50,28.74],[77.50,28.70]]]}");
        var mp = GeoJsonUtil.parseMultiPolygon(polyJson);

        ProjectGeometry geo = geometryRepository.save(ProjectGeometry.builder()
                .projectId(projectA.getId())
                .organizationId(projectA.getOrganizationId())
                .geometryType("MultiPolygon")
                .status("APPROVED")
                .approvedGeometry(mp)
                .areaHectares(120.0)
                .build());
        ProjectGeometryVersion gv = geometryVersionRepository.save(ProjectGeometryVersion.builder()
                .projectGeometryId(geo.getId())
                .projectId(projectA.getId())
                .versionNumber(1)
                .sourceType("GEOJSON")
                .geometryData(mp)
                .areaHectares(120.0)
                .build());
        geo.setCurrentVersionId(gv.getId());
        geometryRepository.save(geo);

        approvedBaseline = baselineRepository.save(SpatialBaseline.builder()
                .projectId(projectA.getId())
                .organizationId(projectA.getOrganizationId())
                .approvedGeometryId(geo.getId())
                .approvedGeometryVersionId(gv.getId())
                .baselinePeriodStart(LocalDate.of(2023, 1, 1))
                .baselinePeriodEnd(LocalDate.of(2023, 12, 31))
                .status("APPROVED")
                .build());
        SpatialBaselineVersion bv = baselineVersionRepository.save(SpatialBaselineVersion.builder()
                .spatialBaselineId(approvedBaseline.getId())
                .projectId(projectA.getId())
                .versionNumber(1)
                .observationCount(4)
                .avgCloudCoverPct(10.0)
                .ndviMean(0.65)
                .ndviMin(0.40)
                .ndviMax(0.82)
                .vegetationCoveragePct(78.0)
                .build());
        approvedBaseline.setCurrentVersionId(bv.getId());
        baselineRepository.save(approvedBaseline);

        draftBaseline = baselineRepository.save(SpatialBaseline.builder()
                .projectId(projectA.getId())
                .organizationId(projectA.getOrganizationId())
                .approvedGeometryId(geo.getId())
                .approvedGeometryVersionId(gv.getId())
                .baselinePeriodStart(LocalDate.of(2022, 1, 1))
                .baselinePeriodEnd(LocalDate.of(2022, 12, 31))
                .status("DRAFT")
                .build());
    }

    @Test
    void testEvidenceQualityClassificationRules() {
        assertEquals("HIGH", EnvironmentalChangeService.classifyEvidenceQuality(90.0, 10.0, 2));
        assertEquals("MEDIUM", EnvironmentalChangeService.classifyEvidenceQuality(60.0, 30.0, 1));
        assertEquals("LOW", EnvironmentalChangeService.classifyEvidenceQuality(35.0, 50.0, 1));
        assertEquals("INSUFFICIENT_DATA", EnvironmentalChangeService.classifyEvidenceQuality(10.0, 5.0, 1));
        assertEquals("INSUFFICIENT_DATA", EnvironmentalChangeService.classifyEvidenceQuality(95.0, 5.0, 0));
    }

    @Test
    void testRejectUnapprovedBaselinePrerequisite() throws Exception {
        Map<String, Object> req = Map.of(
                "title", "Invalid Draft Baseline Test",
                "baselineId", draftBaseline.getId().toString(),
                "periodStart", "2025-01-01",
                "periodEnd", "2025-03-31"
        );
        mockMvc.perform(post("/api/v1/projects/" + projectAId + "/environmental-changes")
                        .header("Authorization", "Bearer " + authorityToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testFullChangeDetectionLifecycleWithAiFallbackAndTenantIsolation() throws Exception {
        Map<String, Object> createReq = Map.of(
                "title", "Q1 2025 Vegetation Change Check",
                "baselineId", approvedBaseline.getId().toString(),
                "periodStart", "2025-01-01",
                "periodEnd", "2025-03-31",
                "declineThreshold", -0.15,
                "gainThreshold", 0.15
        );

        MvcResult createRes = mockMvc.perform(post("/api/v1/projects/" + projectAId + "/environmental-changes")
                        .header("Authorization", "Bearer " + authorityToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CREATED"))
                .andReturn();

        String assessmentId = objectMapper.readTree(createRes.getResponse().getContentAsString()).get("id").asText();

        Map<String, Object> processReq = Map.of(
                "currentNdviOverride", 0.35,
                "validPixelCoverageOverridePct", 88.0,
                "cloudCoverOverridePct", 12.0,
                "temporalWindows", List.of(Map.of(
                        "periodLabel", "Q1-2025",
                        "windowStart", "2025-01-01",
                        "windowEnd", "2025-03-31",
                        "ndviMean", 0.35,
                        "cloudCoverPct", 12.0,
                        "validPixelPct", 88.0
                ))
        );

        mockMvc.perform(post("/api/v1/projects/" + projectAId + "/environmental-changes/" + assessmentId + "/process")
                        .header("Authorization", "Bearer " + authorityToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(processReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.evidenceQuality").value("HIGH"));

        mockMvc.perform(get("/api/v1/projects/" + projectAId + "/environmental-changes/" + assessmentId + "/metrics")
                        .header("Authorization", "Bearer " + authorityToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.baselineNdviMean").value(0.65))
                .andExpect(jsonPath("$.currentNdviMean").value(0.35))
                .andExpect(jsonPath("$.ndviDeltaMean").value(-0.3));

        mockMvc.perform(get("/api/v1/projects/" + projectAId + "/environmental-changes/" + assessmentId + "/zones")
                        .header("Authorization", "Bearer " + authorityToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].scientificClassification").value("OBSERVED_VEGETATION_DECLINE"));

        mockMvc.perform(get("/api/v1/projects/" + projectAId + "/environmental-changes/" + assessmentId + "/ai-interpretation")
                        .header("Authorization", "Bearer " + authorityToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.modelId").value("Qwen/Qwen3-VL-2B-Instruct"));

        mockMvc.perform(post("/api/v1/projects/" + projectAId + "/environmental-changes/" + assessmentId + "/submit")
                        .header("Authorization", "Bearer " + authorityToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comments\":\"Ready for authority inspection\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewStatus").value("SUBMITTED_FOR_REVIEW"));

        mockMvc.perform(post("/api/v1/projects/" + projectAId + "/environmental-changes/" + assessmentId + "/approve")
                        .header("Authorization", "Bearer " + authorityToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comments\":\"Verified\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewStatus").value("APPROVED"));

        mockMvc.perform(get("/api/v1/projects/" + projectAId + "/environmental-changes")
                        .header("Authorization", "Bearer " + orgBToken))
                .andExpect(status().isForbidden());
    }
}
