package com.ritam.compliance;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ritam.mitigation.entity.MitigationAction;
import com.ritam.mitigation.repository.MitigationActionRepository;
import com.ritam.obligation.entity.EnvironmentalObligation;
import com.ritam.obligation.entity.ObligationCategory;
import com.ritam.obligation.entity.ObligationStatus;
import com.ritam.obligation.repository.EnvironmentalObligationRepository;
import com.ritam.project.entity.Project;
import com.ritam.project.repository.ProjectRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase7And8EndToEndIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private EnvironmentalObligationRepository obligationRepository;
    @Autowired private MitigationActionRepository mitigationActionRepository;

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

    private byte[] makeSamplePngBytes() throws Exception {
        BufferedImage img = new BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    @Test
    void testPhase7FieldVaultVisionAndPhase8ComplianceDecisionEndToEnd() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String authToken = registerToken("auth78-" + suffix + "@ritam.gov.in", "AUTHORITY", "Org78-" + suffix);
        String devToken = registerToken("dev78-" + suffix + "@ritam.org", "DEVELOPER", "Org78-" + suffix);
        String rivalToken = registerToken("rival78-" + suffix + "@other.org", "DEVELOPER", "Rival78-" + suffix);

        // Create Project
        MvcResult projRes = mockMvc.perform(post("/api/v1/projects/")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Phase 7-8 Corridor %s","description":"Field & Compliance",
                                "geojson_boundary":{"type":"Polygon","coordinates":[[[77.50,28.70],[77.54,28.70],[77.54,28.74],[77.50,28.74],[77.50,28.70]]]}}
                                """.formatted(suffix)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID projectId = UUID.fromString(objectMapper.readTree(projRes.getResponse().getContentAsString()).get("id").asText());
        Project project = projectRepository.findById(projectId).orElseThrow();

        // Seed 2 Obligations: Tree Survival (8000/10000 = 80% >= 75%) & Water Conservation (no evidence)
        EnvironmentalObligation survivalOb = obligationRepository.save(EnvironmentalObligation.builder()
                .projectId(projectId).organizationId(project.getOrganizationId())
                .category(ObligationCategory.TREE_SURVIVAL)
                .description("Maintain minimum 75% tree survival")
                .requiredTarget(75.0).targetUnit("PERCENT")
                .complianceCriteriaJson(Map.of("required_survival_pct", 75.0))
                .deadline(OffsetDateTime.now().plusDays(60))
                .status(ObligationStatus.IN_PROGRESS).build());

        mitigationActionRepository.save(MitigationAction.builder()
                .projectId(projectId).obligationId(survivalOb.getId())
                .actionType("PLANTATION").targetQuantity(10000).verifiedQuantity(10000).survivingQuantity(8000)
                .build());

        EnvironmentalObligation waterOb = obligationRepository.save(EnvironmentalObligation.builder()
                .projectId(projectId).organizationId(project.getOrganizationId())
                .category(ObligationCategory.WATER_CONSERVATION)
                .description("Quarterly groundwater recharge check")
                .requiredTarget(0.0).targetUnit("UNITS")
                .deadline(OffsetDateTime.now().plusDays(30))
                .status(ObligationStatus.PENDING).build());

        // Phase 7: Create Field Inspection
        MvcResult insRes = mockMvc.perform(post("/api/v1/projects/" + projectId + "/field-inspections")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Tree Survival Ground Verification",
                                "obligationId", survivalOb.getId().toString(),
                                "targetLat", 28.72,
                                "targetLng", 77.52,
                                "priority", "HIGH"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CREATED"))
                .andReturn();
        String inspectionId = objectMapper.readTree(insRes.getResponse().getContentAsString()).get("id").asText();

        // Upload Field Photo Evidence inside boundary
        MockMultipartFile photo = new MockMultipartFile("file", "saplings.png", "image/png", makeSamplePngBytes());
        MvcResult evRes = mockMvc.perform(multipart("/api/v1/evidence/upload")
                        .file(photo)
                        .param("project_id", projectId.toString())
                        .param("obligation_id", survivalOb.getId().toString())
                        .param("evidence_type", "FIELD_PHOTO")
                        .param("lat", "28.72")
                        .param("lng", "77.52")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isCreated())
                .andReturn();
        String evidenceId = objectMapper.readTree(evRes.getResponse().getContentAsString()).get("id").asText();

        // Validate Evidence (SHA-256 + Boundary)
        mockMvc.perform(post("/api/v1/evidence/" + evidenceId + "/validate")
                        .param("inspectionId", inspectionId)
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sha256Verified").value(true))
                .andExpect(jsonPath("$.withinApprovedBoundary").value(true))
                .andExpect(jsonPath("$.validationStatus").value("VALID"));

        // Run Vision Analysis (graceful fallback if vision microservice not running, Apache-2.0 metadata)
        mockMvc.perform(post("/api/v1/evidence/" + evidenceId + "/vision-analyze")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.detectorLicense").value("Apache-2.0"))
                .andExpect(jsonPath("$.segmenterLicense").value("Apache-2.0"));

        // Link Evidence to Obligation & Authority Verify
        mockMvc.perform(post("/api/v1/evidence/" + evidenceId + "/link-obligation")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "obligationId", survivalOb.getId().toString(),
                                "inspectionId", inspectionId,
                                "rationale", "Verified plantation plot photo"
                        ))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/evidence/" + evidenceId + "/authority-review")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"VERIFIED\",\"comments\":\"Verified by authority\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verification_status").value("VERIFIED"));

        // Search Evidence Vault
        mockMvc.perform(get("/api/v1/projects/" + projectId + "/evidence-vault")
                        .param("verificationStatus", "VERIFIED")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(evidenceId));

        // Phase 8: Generate Compliance Decision
        MvcResult compRes = mockMvc.perform(post("/api/v1/projects/" + projectId + "/compliance-decisions")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.compliantCount").value(1))
                .andExpect(jsonPath("$.insufficientEvidenceCount").value(1))
                .andExpect(jsonPath("$.nonCompliantCount").value(0)) // Missing evidence != NON_COMPLIANT
                .andReturn();
        String compId = objectMapper.readTree(compRes.getResponse().getContentAsString()).get("id").asText();

        // Check obligation-wise calculation: 8000 / 10000 = 80% COMPLIANT, water = INSUFFICIENT_EVIDENCE
        mockMvc.perform(get("/api/v1/projects/" + projectId + "/compliance-decisions/" + compId + "/obligations")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.ruleType == 'SURVIVAL_PERCENTAGE')].calculatedPct").value(80.0))
                .andExpect(jsonPath("$[?(@.ruleType == 'SURVIVAL_PERCENTAGE')].complianceStatus").value("COMPLIANT"))
                .andExpect(jsonPath("$[?(@.ruleType == 'EVIDENCE_PRESENCE')].complianceStatus").value("INSUFFICIENT_EVIDENCE"));

        // Developer cannot approve compliance decision
        mockMvc.perform(post("/api/v1/projects/" + projectId + "/compliance-decisions/" + compId + "/decide")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decisionStatus\":\"APPROVED\"}"))
                .andExpect(status().isForbidden());

        // Authority requests additional evidence -> triggers bidirectional Phase 7 Field Inspection for waterOb gap
        mockMvc.perform(post("/api/v1/projects/" + projectId + "/compliance-decisions/" + compId + "/decide")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decisionStatus\":\"ADDITIONAL_EVIDENCE_REQUIRED\",\"comments\":\"Need water recharge check\",\"createFieldInspectionForGaps\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.decisionStatus").value("ADDITIONAL_EVIDENCE_REQUIRED"));

        mockMvc.perform(get("/api/v1/projects/" + projectId + "/field-inspections")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // Downloadable PDF Report
        MvcResult pdfRes = mockMvc.perform(get("/api/v1/projects/" + projectId + "/compliance-decisions/" + compId + "/report.pdf")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andReturn();
        String pdfHead = new String(pdfRes.getResponse().getContentAsByteArray(), 0, 5);
        assertTrue(pdfHead.startsWith("%PDF-"));

        // Tenant Isolation
        mockMvc.perform(get("/api/v1/projects/" + projectId + "/compliance-decisions")
                        .header("Authorization", "Bearer " + rivalToken))
                .andExpect(status().isForbidden());
    }
}
