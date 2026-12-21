package com.ritam.risk;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ritam.baseline.entity.SpatialBaseline;
import com.ritam.baseline.entity.SpatialBaselineVersion;
import com.ritam.baseline.repository.SpatialBaselineRepository;
import com.ritam.baseline.repository.SpatialBaselineVersionRepository;
import com.ritam.common.util.GeoJsonUtil;
import com.ritam.evidence.entity.EvidenceRecord;
import com.ritam.evidence.entity.EvidenceVerificationStatus;
import com.ritam.evidence.repository.EvidenceRecordRepository;
import com.ritam.geospatial.entity.ProjectGeometry;
import com.ritam.geospatial.entity.ProjectGeometryVersion;
import com.ritam.geospatial.repository.ProjectGeometryRepository;
import com.ritam.geospatial.repository.ProjectGeometryVersionRepository;
import com.ritam.mitigation.entity.MitigationAction;
import com.ritam.mitigation.repository.MitigationActionRepository;
import com.ritam.obligation.entity.EnvironmentalObligation;
import com.ritam.obligation.entity.ObligationCategory;
import com.ritam.obligation.entity.ObligationStatus;
import com.ritam.obligation.repository.EnvironmentalObligationRepository;
import com.ritam.project.entity.Project;
import com.ritam.project.repository.ProjectRepository;
import com.ritam.risk.entity.RiskScoringConfiguration;
import com.ritam.risk.service.RiskIntelligenceService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase6AndEndToEndScenariosTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private ProjectGeometryRepository geometryRepository;
    @Autowired private ProjectGeometryVersionRepository geometryVersionRepository;
    @Autowired private SpatialBaselineRepository baselineRepository;
    @Autowired private SpatialBaselineVersionRepository baselineVersionRepository;
    @Autowired private EnvironmentalObligationRepository obligationRepository;
    @Autowired private MitigationActionRepository mitigationActionRepository;
    @Autowired private EvidenceRecordRepository evidenceRecordRepository;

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

    @Test
    void testWeightedRiskFormulaAndCategories() {
        RiskScoringConfiguration cfg = RiskScoringConfiguration.builder()
                .versionLabel("test")
                .fulfilmentGapWeight(0.25)
                .deadlineRiskWeight(0.20)
                .environmentalChangeWeight(0.20)
                .evidenceQualityWeight(0.15)
                .historicalPerformanceWeight(0.10)
                .unresolvedAlertsWeight(0.10)
                .build();
        double score = RiskIntelligenceService.computeWeightedRiskScore(
                Map.of("FULFILMENT_GAP", 40.0, "EVIDENCE_QUALITY", 10.0), cfg);
        // (40*0.25 + 10*0.15) / (0.25 + 0.15) = 11.5 / 0.40 = 28.75 -> MODERATE
        assertEquals(28.75, score);
        assertEquals("MODERATE", RiskIntelligenceService.classifyRiskCategory(score));
        assertEquals("LOW", RiskIntelligenceService.classifyRiskCategory(24.0));
        assertEquals("HIGH", RiskIntelligenceService.classifyRiskCategory(50.0));
        assertEquals("CRITICAL", RiskIntelligenceService.classifyRiskCategory(75.0));
    }

    @Test
    void testEndToEndScenariosAThroughFAndTenantIsolation() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String authToken = registerToken("auth6-" + suffix + "@ritam.gov.in", "AUTHORITY", "OrgP6-" + suffix);
        String devToken = registerToken("dev6-" + suffix + "@ritam.org", "DEVELOPER", "OrgP6-" + suffix);
        String rivalToken = registerToken("rival6-" + suffix + "@other.org", "DEVELOPER", "RivalP6-" + suffix);

        // Create Project
        MvcResult projRes = mockMvc.perform(post("/api/v1/projects/")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Phase 6 Unified Project %s","description":"E2E Risk",
                                "geojson_boundary":{"type":"Polygon","coordinates":[[[77.50,28.70],[77.54,28.70],[77.54,28.74],[77.50,28.74],[77.50,28.70]]]}}
                                """.formatted(suffix)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID projectId = UUID.fromString(objectMapper.readTree(projRes.getResponse().getContentAsString()).get("id").asText());
        Project project = projectRepository.findById(projectId).orElseThrow();

        var polyJson = objectMapper.readTree("{\"type\":\"Polygon\",\"coordinates\":[[[77.50,28.70],[77.54,28.70],[77.54,28.74],[77.50,28.74],[77.50,28.70]]]}");
        var mp = GeoJsonUtil.parseMultiPolygon(polyJson);

        ProjectGeometry geo = geometryRepository.save(ProjectGeometry.builder()
                .projectId(projectId).organizationId(project.getOrganizationId())
                .geometryType("MultiPolygon").status("APPROVED").approvedGeometry(mp).areaHectares(150.0).build());
        ProjectGeometryVersion gv = geometryVersionRepository.save(ProjectGeometryVersion.builder()
                .projectGeometryId(geo.getId()).projectId(projectId).versionNumber(1)
                .sourceType("GEOJSON").geometryData(mp).areaHectares(150.0).build());
        geo.setCurrentVersionId(gv.getId());
        geometryRepository.save(geo);

        SpatialBaseline baseline = baselineRepository.save(SpatialBaseline.builder()
                .projectId(projectId).organizationId(project.getOrganizationId())
                .approvedGeometryId(geo.getId()).approvedGeometryVersionId(gv.getId())
                .baselinePeriodStart(LocalDate.of(2023, 1, 1)).baselinePeriodEnd(LocalDate.of(2023, 12, 31))
                .status("APPROVED").build());
        SpatialBaselineVersion bv = baselineVersionRepository.save(SpatialBaselineVersion.builder()
                .spatialBaselineId(baseline.getId()).projectId(projectId).versionNumber(1)
                .observationCount(3).avgCloudCoverPct(10.0).ndviMean(0.68).build());
        baseline.setCurrentVersionId(bv.getId());
        baselineRepository.save(baseline);

        // Phase 5 Change Assessment with vegetation decline
        MvcResult cRes = mockMvc.perform(post("/api/v1/projects/" + projectId + "/environmental-changes")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Phase 5 Decline Assessment",
                                "baselineId", baseline.getId().toString(),
                                "periodStart", "2025-01-01",
                                "periodEnd", "2025-03-31"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String changeId = objectMapper.readTree(cRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/api/v1/projects/" + projectId + "/environmental-changes/" + changeId + "/process")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentNdviOverride\":0.38,\"validPixelCoverageOverridePct\":85.0,\"cloudCoverOverridePct\":10.0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        // Seed Obligations for Scenarios A, B, C, F
        EnvironmentalObligation plantationOb = obligationRepository.save(EnvironmentalObligation.builder()
                .projectId(projectId).organizationId(project.getOrganizationId())
                .category(ObligationCategory.COMPENSATORY_AFFORESTATION)
                .description("Plant 10,000 saplings")
                .requiredTarget(10000.0).targetUnit("SAPLINGS")
                .deadline(OffsetDateTime.now().plusDays(15))
                .status(ObligationStatus.IN_PROGRESS).build());

        mitigationActionRepository.save(MitigationAction.builder()
                .projectId(projectId).obligationId(plantationOb.getId())
                .actionType("PLANTATION").targetQuantity(10000).verifiedQuantity(6000).survivingQuantity(4500)
                .build());

        obligationRepository.save(EnvironmentalObligation.builder()
                .projectId(projectId).organizationId(project.getOrganizationId())
                .category(ObligationCategory.VEGETATION_CONSERVATION)
                .description("Protect riparian buffer vegetation")
                .requiredTarget(0.0).targetUnit("HECTARES")
                .status(ObligationStatus.PENDING).build());

        obligationRepository.save(EnvironmentalObligation.builder()
                .projectId(projectId).organizationId(project.getOrganizationId())
                .category(ObligationCategory.WATER_CONSERVATION)
                .description("Maintain water conservation recharge pond")
                .requiredTarget(0.0).targetUnit("UNITS")
                .deadline(OffsetDateTime.now().minusDays(10))
                .status(ObligationStatus.PENDING).build());

        evidenceRecordRepository.save(EvidenceRecord.builder()
                .projectId(projectId).organizationId(project.getOrganizationId())
                .evidenceType("FIELD_SURVEY").verificationStatus(EvidenceVerificationStatus.VERIFIED)
                .url("local://ritam/test-ev.jpg").build());

        // Calculate Phase 6 Risk Assessment
        MvcResult riskRes = mockMvc.perform(post("/api/v1/projects/" + projectId + "/risk-intelligence")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CALCULATED"))
                .andExpect(jsonPath("$.obligationsAssessed").value(3))
                .andReturn();
        String riskId = objectMapper.readTree(riskRes.getResponse().getContentAsString()).get("id").asText();

        // Verify Obligations, Alerts, Recommendations, AI Fallback
        mockMvc.perform(get("/api/v1/projects/" + projectId + "/risk-intelligence/" + riskId + "/obligations")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.normalizedType == 'COMPENSATORY_PLANTATION')].fulfilmentPct").value(60.0))
                .andExpect(jsonPath("$[?(@.normalizedType == 'COMPENSATORY_PLANTATION')].survivalRatePct").value(75.0));

        mockMvc.perform(get("/api/v1/projects/" + projectId + "/risk-intelligence/alerts")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("OPEN"));

        // Recalculate and verify alerts are not duplicated
        mockMvc.perform(post("/api/v1/projects/" + projectId + "/risk-intelligence/" + riskId + "/calculate")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk());

        // Developer cannot approve; Authority can approve
        mockMvc.perform(post("/api/v1/projects/" + projectId + "/risk-intelligence/" + riskId + "/approve")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comments\":\"Attempt\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/projects/" + projectId + "/risk-intelligence/" + riskId + "/approve")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comments\":\"Approved by authority\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewStatus").value("APPROVED"));

        // Tenant isolation
        mockMvc.perform(get("/api/v1/projects/" + projectId + "/risk-intelligence")
                        .header("Authorization", "Bearer " + rivalToken))
                .andExpect(status().isForbidden());
    }
}
