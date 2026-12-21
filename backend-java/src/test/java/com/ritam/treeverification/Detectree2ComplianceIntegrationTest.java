package com.ritam.treeverification;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ritam.integration.ai.VisionServiceClient;
import com.ritam.obligation.entity.EnvironmentalObligation;
import com.ritam.obligation.entity.ObligationCategory;
import com.ritam.obligation.repository.EnvironmentalObligationRepository;
import com.ritam.project.entity.Project;
import com.ritam.project.repository.ProjectRepository;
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
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Detectree2ComplianceIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private EnvironmentalObligationRepository obligationRepository;

    @MockBean private VisionServiceClient visionServiceClient;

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
    void fullDetectree2WorkflowValidationTemporalMatchingComplianceAndIsolation() throws Exception {
        String sfx = UUID.randomUUID().toString().substring(0, 8);
        String authToken = registerToken("d2auth-" + sfx + "@ritam.gov.in", "AUTHORITY", "D2OrgA-" + sfx);
        String devToken = registerToken("d2dev-" + sfx + "@ritam.org", "DEVELOPER", "D2OrgA-" + sfx);
        String rivalToken = registerToken("d2rival-" + sfx + "@other.org", "DEVELOPER", "D2OrgB-" + sfx);

        MvcResult projRes = mockMvc.perform(post("/api/v1/projects/")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Detectree2 Corridor %s","description":"Tree verification",
                                "geojson_boundary":{"type":"Polygon","coordinates":[[[77.50,28.70],[77.54,28.70],[77.54,28.74],[77.50,28.74],[77.50,28.70]]]}}
                                """.formatted(sfx)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID projectId = UUID.fromString(objectMapper.readTree(projRes.getResponse().getContentAsString()).get("id").asText());
        Project project = projectRepository.findById(projectId).orElseThrow();

        EnvironmentalObligation vegOb = obligationRepository.save(EnvironmentalObligation.builder()
                .projectId(projectId).organizationId(project.getOrganizationId())
                .category(ObligationCategory.VEGETATION_CONSERVATION)
                .description("Preserve existing corridor trees")
                .requiredTarget(100.0).targetUnit("TREES").build());

        // 1. Sentinel-2 10m image rejected by Detectree2 validator
        when(visionServiceClient.validateDetectree2Imagery(any(), eq("s2_10m.tif"), anyDouble()))
                .thenReturn(Map.of(
                        "eligible_for_detectree2", false,
                        "quality_status", "UNSUPPORTED_RESOLUTION",
                        "routing_target", "SENTINEL2_VEGETATION_PIPELINE",
                        "gsd_m", 10.0,
                        "crs", "EPSG:32643"
                ));
        MockMultipartFile s2File = new MockMultipartFile("file", "s2_10m.tif", "image/tiff", "S2-MOCK".getBytes(StandardCharsets.UTF_8));
        MvcResult s2Res = mockMvc.perform(multipart("/api/v1/projects/" + projectId + "/detectree2/datasets")
                        .file(s2File)
                        .param("dataset_type", "HISTORICAL_BASELINE")
                        .param("capture_date", "2025-01-10")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.imageryQualityStatus").value("UNSUPPORTED_RESOLUTION"))
                .andReturn();
        String s2Id = objectMapper.readTree(s2Res.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/api/v1/projects/" + projectId + "/detectree2/datasets/" + s2Id + "/detect")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isBadRequest());

        // 2. Upload eligible Historical UAV + Post-Completion UAV GeoTIFFs
        when(visionServiceClient.validateDetectree2Imagery(any(), argThat(n -> n != null && n.startsWith("uav_")), anyDouble()))
                .thenReturn(Map.of(
                        "eligible_for_detectree2", true,
                        "quality_status", "ELIGIBLE",
                        "routing_target", "DETECTREE2_CROWN_PIPELINE",
                        "gsd_m", 0.05,
                        "crs", "EPSG:32643"
                ));

        MockMultipartFile histFile = new MockMultipartFile("file", "uav_hist.tif", "image/tiff", "HIST-UAV".getBytes(StandardCharsets.UTF_8));
        MvcResult histDsRes = mockMvc.perform(multipart("/api/v1/projects/" + projectId + "/detectree2/datasets")
                        .file(histFile)
                        .param("dataset_type", "HISTORICAL_BASELINE")
                        .param("capture_date", "2025-02-01")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.imageryQualityStatus").value("ELIGIBLE"))
                .andReturn();
        String histDsId = objectMapper.readTree(histDsRes.getResponse().getContentAsString()).get("id").asText();

        // Duplicate upload rejected
        mockMvc.perform(multipart("/api/v1/projects/" + projectId + "/detectree2/datasets")
                        .file(histFile)
                        .param("dataset_type", "HISTORICAL_BASELINE")
                        .param("capture_date", "2025-02-01")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isBadRequest());

        MockMultipartFile postFile = new MockMultipartFile("file", "uav_post.tif", "image/tiff", "POST-UAV".getBytes(StandardCharsets.UTF_8));
        MvcResult postDsRes = mockMvc.perform(multipart("/api/v1/projects/" + projectId + "/detectree2/datasets")
                        .file(postFile)
                        .param("dataset_type", "POST_COMPLETION")
                        .param("capture_date", "2026-06-01")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isCreated())
                .andReturn();
        String postDsId = objectMapper.readTree(postDsRes.getResponse().getContentAsString()).get("id").asText();

        // 3. Run Detectree2 detection on both datasets
        Map<String, Object> crownGeom = Map.of(
                "type", "Polygon",
                "coordinates", List.of(List.of(
                        List.of(77.5100, 28.7100), List.of(77.5101, 28.7100),
                        List.of(77.5101, 28.7101), List.of(77.5100, 28.7101),
                        List.of(77.5100, 28.7100)
                ))
        );
        when(visionServiceClient.detectDetectree2Crowns(any(), any(), anyDouble())).thenReturn(Map.of(
                "pipeline_status", "COMPLETED",
                "total_detected_crown_count", 1,
                "total_crown_covered_area_sqm", 25.0,
                "average_crown_area_sqm", 25.0,
                "median_crown_area_sqm", 25.0,
                "rejected_detections", 0,
                "processing_ms", 120,
                "model_status", Map.of("model_name", "detectree2-230103_randresize_full", "model_version", "230103_randresize_full"),
                "crowns", List.of(Map.of(
                        "confidence", 0.91,
                        "crown_area_sqm", 25.0,
                        "centroid_4326", List.of(77.51005, 28.71005),
                        "crown_geometry", crownGeom
                ))
        ));

        MvcResult run1Res = mockMvc.perform(post("/api/v1/projects/" + projectId + "/detectree2/datasets/" + histDsId + "/detect")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.detectionCount").value(1))
                .andReturn();
        String run1Id = objectMapper.readTree(run1Res.getResponse().getContentAsString()).get("id").asText();

        MvcResult run2Res = mockMvc.perform(post("/api/v1/projects/" + projectId + "/detectree2/datasets/" + postDsId + "/detect")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isCreated())
                .andReturn();
        String run2Id = objectMapper.readTree(run2Res.getResponse().getContentAsString()).get("id").asText();

        // 4. Temporal Comparison & Anomaly Persistence
        when(visionServiceClient.compareDetectree2Temporal(any())).thenReturn(Map.of(
                "summary", Map.of("historical_detected_crown_count", 1, "post_completion_detected_crown_count", 0, "potential_loss_count", 1),
                "matches", List.of(),
                "anomalies", List.of(Map.of(
                        "anomaly_type", "POTENTIAL_TREE_LOSS_CLUSTER",
                        "severity", "HIGH",
                        "confidence", 0.80,
                        "affected_count", 1,
                        "change_geometry", crownGeom
                ))
        ));

        mockMvc.perform(post("/api/v1/projects/" + projectId + "/detectree2/compare")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"historicalRunId":"%s","currentRunId":"%s","relatedObligationId":"%s"}
                                """.formatted(run1Id, run2Id, vegOb.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.potential_loss_count").value(1));

        MvcResult anomRes = mockMvc.perform(get("/api/v1/projects/" + projectId + "/detectree2/anomalies")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andReturn();
        String anomalyId = objectMapper.readTree(anomRes.getResponse().getContentAsString()).get(0).get("id").asText();

        // 5. Developer cannot review anomaly (403); Authority confirms loss -> Compliance NON_COMPLIANT
        mockMvc.perform(post("/api/v1/projects/" + projectId + "/detectree2/anomalies/" + anomalyId + "/review")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newStatus\":\"CONFIRMED_LOSS\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/projects/" + projectId + "/detectree2/anomalies/" + anomalyId + "/review")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newStatus\":\"CONFIRMED_LOSS\",\"comments\":\"Verified on site\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("CONFIRMED_LOSS"));

        mockMvc.perform(post("/api/v1/projects/" + projectId + "/compliance-decisions")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nonCompliantCount").value(1));

        // 6. Tenant isolation
        mockMvc.perform(get("/api/v1/projects/" + projectId + "/detectree2/anomalies")
                        .header("Authorization", "Bearer " + rivalToken))
                .andExpect(status().isForbidden());
    }
}
