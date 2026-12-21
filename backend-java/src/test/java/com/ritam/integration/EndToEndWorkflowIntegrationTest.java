package com.ritam.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EndToEndWorkflowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private CopernicusClient copernicusClient;

    @MockBean
    private ObjectStorageService objectStorageService;

    @BeforeEach
    void setupMocks() {
        when(objectStorageService.upload(anyString(), any(), any()))
                .thenAnswer(inv -> "http://localhost:9000/ritam-evidence/" + inv.getArgument(0));
        when(objectStorageService.download(anyString()))
                .thenReturn(new ByteArrayInputStream("evidence-bytes".getBytes(StandardCharsets.UTF_8)));
    }

    private String registerAndGetToken(String email, String role, String orgName) throws Exception {
        String body = """
                {
                  "email": "%s",
                  "password": "Password123!",
                  "full_name": "Test User",
                  "role": "%s",
                  "organization_name": "%s"
                }
                """.formatted(email, role, orgName);

        MvcResult res = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.access_token").isNotEmpty())
                .andReturn();

        return objectMapper.readTree(res.getResponse().getContentAsString()).get("access_token").asText();
    }

    @Test
    void fullEnvironmentalComplianceWorkflowAndTenantIsolation() throws Exception {
        String devToken = registerAndGetToken("dev1@orgA.com", "DEVELOPER", "OrgAlpha");
        String officerToken = registerAndGetToken("officer1@orgA.com", "FIELD_OFFICER", "OrgAlpha");
        String otherOrgToken = registerAndGetToken("dev2@orgB.com", "DEVELOPER", "OrgBeta");

        // 1. Auth /me and form-urlencoded login
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + devToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("dev1@orga.com"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("username", "dev1@orgA.com")
                        .param("password", "Password123!"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.access_token").isNotEmpty());

        // 2. Create Project with Polygon boundary
        String projectBody = """
                {
                  "name": "Delhi-Meerut Eco Corridor",
                  "description": "Compensatory afforestation zone",
                  "geojson_boundary": {
                    "type": "Polygon",
                    "coordinates": [[[77.50, 28.70], [77.52, 28.70], [77.52, 28.72], [77.50, 28.72], [77.50, 28.70]]]
                  }
                }
                """;

        MvcResult projRes = mockMvc.perform(post("/api/v1/projects/")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(projectBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.area_hectares").isNumber())
                .andReturn();

        JsonNode projJson = objectMapper.readTree(projRes.getResponse().getContentAsString());
        String projectId = projJson.get("id").asText();
        assertThat(projJson.get("area_hectares").asDouble()).isGreaterThan(100.0);

        // 3. Tenant isolation: OrgBeta cannot read OrgAlpha's project
        mockMvc.perform(get("/api/v1/projects/" + projectId)
                        .header("Authorization", "Bearer " + otherOrgToken))
                .andExpect(status().isForbidden());

        // 4. Create Historical Baseline
        String baselineBody = """
                {
                  "project_id": "%s",
                  "estimated_trees": 5000,
                  "green_cover_percentage": 68.5,
                  "vegetation_condition": "MODERATE_CANOPY",
                  "observation_date": "2026-01-15",
                  "ndvi_mean": 0.58
                }
                """.formatted(projectId);

        mockMvc.perform(post("/api/v1/baselines")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(baselineBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ndvi_mean").value(0.58));

        // 5. Create Environmental Obligation
        String obligationBody = """
                {
                  "project_id": "%s",
                  "category": "COMPENSATORY_AFFORESTATION",
                  "description": "Plant and maintain 1000 native saplings",
                  "required_target": 1000,
                  "verification_frequency_days": 90
                }
                """.formatted(projectId);

        MvcResult obRes = mockMvc.perform(post("/api/v1/obligations")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(obligationBody))
                .andExpect(status().isCreated())
                .andReturn();
        String obligationId = objectMapper.readTree(obRes.getResponse().getContentAsString()).get("id").asText();

        // 6. Satellite Scene Search + NDVI Compare -> ChangeEvent
        when(copernicusClient.searchScenes(any(), any(), any(), anyDouble()))
                .thenReturn(List.of(new SceneSummary("S2A_TILE_001", "2026-08-10T05:30:00Z", 5.2, "sentinel-2-l2a")));
        when(copernicusClient.computeNdviStats(any(), eq(java.time.LocalDate.of(2026, 1, 1)), any(), anyDouble()))
                .thenReturn(new NdviStats(0.62, 0.30, 0.85, 1));
        when(copernicusClient.computeNdviStats(any(), eq(java.time.LocalDate.of(2026, 8, 1)), any(), anyDouble()))
                .thenReturn(new NdviStats(0.35, 0.10, 0.65, 1));

        mockMvc.perform(get("/api/v1/satellite/" + projectId + "/scenes")
                        .header("Authorization", "Bearer " + devToken)
                        .param("start_date", "2026-08-01")
                        .param("end_date", "2026-08-30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1));

        MvcResult cmpRes = mockMvc.perform(get("/api/v1/satellite/" + projectId + "/compare")
                        .header("Authorization", "Bearer " + devToken)
                        .param("baseline_date_from", "2026-01-01")
                        .param("baseline_date_to", "2026-01-31")
                        .param("current_date_from", "2026-08-01")
                        .param("current_date_to", "2026-08-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.classification").value("VEGETATION_LOSS"))
                .andExpect(jsonPath("$.change_event_id").isNotEmpty())
                .andReturn();

        String changeEventId = objectMapper.readTree(cmpRes.getResponse().getContentAsString()).get("change_event_id").asText();

        // 7. RBAC: DEVELOPER cannot review monitoring event; FIELD_OFFICER can
        mockMvc.perform(post("/api/v1/monitoring/" + changeEventId + "/review")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONFIRMED\",\"target_trees\":100}"))
                .andExpect(status().isForbidden());

        MvcResult revRes = mockMvc.perform(post("/api/v1/monitoring/" + changeEventId + "/review")
                        .header("Authorization", "Bearer " + officerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONFIRMED\",\"target_trees\":100,\"obligation_id\":\"" + obligationId + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mitigation_action_id").isNotEmpty())
                .andReturn();

        String actionId = objectMapper.readTree(revRes.getResponse().getContentAsString()).get("mitigation_action_id").asText();

        // 8. Field Tree Record + Verify (real persistence)
        MockMultipartFile photo = new MockMultipartFile("file", "sapling.jpg", "image/jpeg", "fake-jpeg-data".getBytes());
        mockMvc.perform(multipart("/api/v1/field/trees/record")
                        .file(photo)
                        .param("tree_tag", "RRTS-001")
                        .param("project_id", projectId)
                        .param("mitigation_action_id", actionId)
                        .param("species", "Azadirachta indica")
                        .param("lat", "28.71")
                        .param("lng", "77.51")
                        .header("Authorization", "Bearer " + officerToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.file_hash_sha256").isNotEmpty());

        mockMvc.perform(post("/api/v1/field/trees/RRTS-001/verify")
                        .header("Authorization", "Bearer " + officerToken)
                        .param("status", "HEALTHY")
                        .param("survival_status", "ALIVE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verification_status").value("VERIFIED"));

        // 9. Evidence Upload -> Verify -> Download
        MockMultipartFile doc = new MockMultipartFile("file", "inspection.pdf", "application/pdf", "pdf-content".getBytes());
        MvcResult evRes = mockMvc.perform(multipart("/api/v1/evidence/upload")
                        .file(doc)
                        .param("project_id", projectId)
                        .param("obligation_id", obligationId)
                        .param("lat", "28.71")
                        .param("lng", "77.51")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.verification_status").value("UPLOADED"))
                .andReturn();
        String evidenceId = objectMapper.readTree(evRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/api/v1/evidence/" + evidenceId + "/verify")
                        .header("Authorization", "Bearer " + officerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"VERIFIED\",\"notes\":\"Verified on-site\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verification_status").value("VERIFIED"));

        mockMvc.perform(get("/api/v1/evidence/" + evidenceId + "/download")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isOk());

        // 10. Compliance Engine + KPI
        mockMvc.perform(get("/api/v1/compliance/" + projectId)
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total_obligations").value(1))
                .andExpect(jsonPath("$.verified_obligation_coverage_pct").isNumber());

        // 11. Reports Summary & Real PDF Export
        mockMvc.perform(get("/api/v1/reports/" + projectId + "/summary")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.obligations_count").value(1));

        MvcResult pdfRes = mockMvc.perform(get("/api/v1/reports/" + projectId + "/export")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn();
        byte[] pdfBytes = pdfRes.getResponse().getContentAsByteArray();
        assertThat(new String(pdfBytes, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    }
}
