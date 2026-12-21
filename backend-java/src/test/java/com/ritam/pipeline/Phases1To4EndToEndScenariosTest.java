package com.ritam.pipeline;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ritam.integration.ai.PaddleOcrClient;
import com.ritam.integration.ai.QwenDocumentClient;
import com.ritam.integration.copernicus.CopernicusClient;
import com.ritam.integration.copernicus.CopernicusClient.NdviStats;
import com.ritam.integration.copernicus.CopernicusClient.SceneSummary;
import com.ritam.storage.ObjectStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phases1To4EndToEndScenariosTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private ObjectStorageService storageService;

    @MockBean
    private PaddleOcrClient paddleOcrClient;

    @MockBean
    private QwenDocumentClient qwenDocumentClient;

    @MockBean
    private CopernicusClient copernicusClient;

    @BeforeEach
    void setupMocks() {
        when(storageService.upload(anyString(), any(), any()))
                .thenAnswer(inv -> "http://localhost:9000/ritam-evidence/" + inv.getArgument(0));
    }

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
    void scenariosAThroughG_FullPipelineValidationFailuresIsolationAndApprovalControls() throws Exception {
        String authToken = registerToken("auth@e2e.org", "AUTHORITY", "E2EOrg");
        String devToken = registerToken("dev@e2e.org", "DEVELOPER", "E2EOrg");
        String rivalToken = registerToken("rival@other.org", "DEVELOPER", "RivalE2E");

        // Create Project
        MvcResult projRes = mockMvc.perform(post("/api/v1/projects/")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"E2E Unified Corridor","description":"Phases 1-4",
                                "geojson_boundary":{"type":"Polygon","coordinates":[[[77.50,28.70],[77.52,28.70],[77.52,28.72],[77.50,28.72],[77.50,28.70]]]}}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String projectId = objectMapper.readTree(projRes.getResponse().getContentAsString()).get("id").asText();

        // Scenario B: Invalid coordinates rejected
        mockMvc.perform(post("/api/v1/projects/" + projectId + "/geospatial/coordinates")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"raw_coordinate_text\":\"195.0, 77.5\",\"classification\":\"PROJECT_BOUNDARY_VERTEX\"}"))
                .andExpect(status().isBadRequest());

        // Scenario C: Self-intersecting bowtie geometry marked INVALID and blocked from submit
        mockMvc.perform(put("/api/v1/projects/" + projectId + "/geospatial/boundary")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"source_crs":"EPSG:4326","geometry":{"type":"Polygon","coordinates":[[[77.50,28.70],[77.52,28.72],[77.52,28.70],[77.50,28.72],[77.50,28.70]]]}}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.validation_status").value("INVALID"));

        mockMvc.perform(post("/api/v1/projects/" + projectId + "/geospatial/boundary/submit")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isBadRequest());

        // Replace with valid boundary & test Scenario G (Developer cannot approve)
        mockMvc.perform(put("/api/v1/projects/" + projectId + "/geospatial/boundary")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"source_crs":"EPSG:4326","geometry":{"type":"Polygon","coordinates":[[[77.50,28.70],[77.52,28.70],[77.52,28.72],[77.50,28.72],[77.50,28.70]]]}}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.validation_status").value("VALID"));

        // Baseline blocked while boundary is unapproved
        mockMvc.perform(post("/api/v1/projects/" + projectId + "/spatial-baselines/")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"baseline_period_start\":\"2025-10-01\",\"baseline_period_end\":\"2025-12-31\"}"))
                .andExpect(status().isBadRequest());

        // Scenario G: Developer gets 403 on boundary approve; Authority succeeds
        mockMvc.perform(post("/api/v1/projects/" + projectId + "/geospatial/boundary/approve")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/projects/" + projectId + "/geospatial/boundary/approve")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        // Scenario D: Insufficient historical imagery marks baseline INCOMPLETE and blocks approval
        when(copernicusClient.searchScenes(any(), any(), any(), anyDouble())).thenReturn(List.of());
        MvcResult incRes = mockMvc.perform(post("/api/v1/projects/" + projectId + "/spatial-baselines/")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"baseline_period_start\":\"2025-01-01\",\"baseline_period_end\":\"2025-01-31\",\"auto_discover\":true}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.baseline.status").value("INCOMPLETE"))
                .andExpect(jsonPath("$.baseline.qualityFlag").value("INSUFFICIENT_IMAGERY"))
                .andReturn();
        String incBaselineId = objectMapper.readTree(incRes.getResponse().getContentAsString()).get("baseline").get("id").asText();

        mockMvc.perform(post("/api/v1/projects/" + projectId + "/spatial-baselines/" + incBaselineId + "/approve")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isBadRequest());

        // Scenario A & E: Satellite discovery -> acquisition failure -> retry success -> complete baseline -> approval
        when(copernicusClient.searchScenes(any(), any(), any(), anyDouble()))
                .thenReturn(List.of(new SceneSummary("S2A_PRE_001", "2025-11-15T05:30:00Z", 4.5, "sentinel-2-l2a")));

        MvcResult obsRes = mockMvc.perform(post("/api/v1/projects/" + projectId + "/satellite/search")
                        .header("Authorization", "Bearer " + devToken)
                        .param("mission", "SENTINEL_2")
                        .param("start_date", "2025-10-01")
                        .param("end_date", "2025-12-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andReturn();
        String obsId = objectMapper.readTree(obsRes.getResponse().getContentAsString()).get(0).get("id").asText();

        // Scenario E: Fail first acquisition, then retry and succeed
        doThrow(new RuntimeException("CDSE transient timeout"))
                .when(copernicusClient).computeNdviStats(any(), any(), any(), anyDouble());

        mockMvc.perform(post("/api/v1/projects/" + projectId + "/satellite/observations/" + obsId + "/acquire")
                        .header("Authorization", "Bearer " + devToken)
                        .param("async", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"));

        doReturn(new NdviStats(0.64, 0.22, 0.88, 1))
                .when(copernicusClient).computeNdviStats(any(), any(), any(), anyDouble());
        doReturn("PNG_BYTES".getBytes(StandardCharsets.UTF_8))
                .when(copernicusClient).fetchNdviOverlayPng(any(), any(), any(), anyDouble(), anyInt(), anyInt());

        mockMvc.perform(post("/api/v1/projects/" + projectId + "/satellite/observations/" + obsId + "/acquire")
                        .header("Authorization", "Bearer " + devToken)
                        .param("async", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PROCESSED"))
                .andExpect(jsonPath("$.attemptCount").value(2));

        // Generate valid baseline & approve (Scenario A + G)
        MvcResult baseRes = mockMvc.perform(post("/api/v1/projects/" + projectId + "/spatial-baselines/")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"baseline_period_start\":\"2025-10-01\",\"baseline_period_end\":\"2025-12-31\",\"ec_approval_date\":\"2025-09-15\",\"project_commencement_date\":\"2026-01-10\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.baseline.status").value("REVIEW_PENDING"))
                .andExpect(jsonPath("$.version.ndviMean").value(0.64))
                .andReturn();
        String baselineId = objectMapper.readTree(baseRes.getResponse().getContentAsString()).get("baseline").get("id").asText();

        mockMvc.perform(post("/api/v1/projects/" + projectId + "/spatial-baselines/" + baselineId + "/approve")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/projects/" + projectId + "/spatial-baselines/" + baselineId + "/approve")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        // Scenario F: Tenant isolation on satellite observations and spatial baselines
        mockMvc.perform(get("/api/v1/projects/" + projectId + "/satellite/observations")
                        .header("Authorization", "Bearer " + rivalToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/projects/" + projectId + "/spatial-baselines/")
                        .header("Authorization", "Bearer " + rivalToken))
                .andExpect(status().isForbidden());
    }
}
