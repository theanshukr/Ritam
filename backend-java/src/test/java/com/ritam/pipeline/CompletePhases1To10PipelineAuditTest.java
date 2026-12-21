package com.ritam.pipeline;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ritam.communication.repository.CommunicationDeliveryLogRepository;
import com.ritam.geospatial.entity.ProjectGeometry;
import com.ritam.geospatial.repository.ProjectGeometryRepository;
import com.ritam.geospatial.repository.ProjectGeometryVersionRepository;
import com.ritam.integration.ai.PaddleOcrClient;
import com.ritam.integration.ai.QwenDocumentClient;
import com.ritam.integration.copernicus.CopernicusClient;
import com.ritam.integration.copernicus.CopernicusClient.NdviStats;
import com.ritam.integration.copernicus.CopernicusClient.SceneSummary;
import com.ritam.obligation.entity.EnvironmentalObligation;
import com.ritam.obligation.repository.EnvironmentalObligationRepository;
import com.ritam.risk.repository.EnvironmentalRiskFactorRepository;
import com.ritam.risk.repository.EnvironmentalRiskRecommendationRepository;
import com.ritam.risk.repository.ObligationEvidenceLinkRepository;
import com.ritam.risk.repository.ObligationFulfilmentMetricRepository;
import com.ritam.risk.repository.ObligationRiskAssessmentRepository;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Full 24-step end-to-end audit test across RITAM Phases 1-10 using H2GIS,
 * real LocalFileStorageService, and mocked external AI/satellite providers.
 * Verifies every remediated defect (BP-01 through BP-08, BP-10, BP-11),
 * RBAC, tenant isolation, immutability, PDF magic bytes, and honest NOT_AVAILABLE states.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "ritam.storage.provider=local",
        "ritam.storage.local.base-path=target/audit-e2e-storage"
})
class CompletePhases1To10PipelineAuditTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private ProjectGeometryRepository projectGeometryRepository;
    @Autowired private ProjectGeometryVersionRepository projectGeometryVersionRepository;
    @Autowired private EnvironmentalObligationRepository obligationRepository;
    @Autowired private ObligationRiskAssessmentRepository obligationRiskRepository;
    @Autowired private ObligationEvidenceLinkRepository riskEvidenceLinkRepository;
    @Autowired private ObligationFulfilmentMetricRepository fulfilmentMetricRepository;
    @Autowired private EnvironmentalRiskFactorRepository riskFactorRepository;
    @Autowired private EnvironmentalRiskRecommendationRepository riskRecommendationRepository;
    @Autowired private CommunicationDeliveryLogRepository deliveryLogRepository;

    @MockBean private PaddleOcrClient paddleOcrClient;
    @MockBean private QwenDocumentClient qwenDocumentClient;
    @MockBean private CopernicusClient copernicusClient;

    private String registerToken(String email, String role, String org) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"Password123!","full_name":"Audit User","role":"%s","organization_name":"%s"}
                                """.formatted(email, role, org)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("access_token").asText();
    }

    private byte[] buildSamplePdf(String text) throws Exception {
        try (PDDocument pdf = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            pdf.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(pdf, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 11);
                cs.newLineAtOffset(50, 720);
                cs.showText(text);
                cs.endText();
            }
            pdf.save(out);
            return out.toByteArray();
        }
    }

    private byte[] buildMinimalKmz(String entryName, byte[] content) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos)) {
            zos.putNextEntry(new ZipEntry(entryName));
            zos.write(content);
            zos.closeEntry();
        }
        return baos.toByteArray();
    }

    @Test
    void full24StepPhases1To10AuditAndRegressionChecks() throws Exception {
        String sfx = UUID.randomUUID().toString().substring(0, 8);

        // Step 1: Register multi-role users across two isolated organizations
        String authToken = registerToken("auth-" + sfx + "@audit.gov.in", "AUTHORITY", "AuditOrgA-" + sfx);
        String devToken = registerToken("dev-" + sfx + "@audit.org", "DEVELOPER", "AuditOrgA-" + sfx);
        String officerToken = registerToken("officer-" + sfx + "@audit.gov.in", "FIELD_OFFICER", "AuditOrgA-" + sfx);
        String rivalToken = registerToken("rival-" + sfx + "@other.org", "DEVELOPER", "AuditOrgB-" + sfx);

        // Step 2: Create Project A and Project B (draft boundary on Project, no approved ProjectGeometry yet)
        MvcResult projARes = mockMvc.perform(post("/api/v1/projects/")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Audit Highway Corridor %s","description":"Full 10-phase E2E audit",
                                "geojson_boundary":{"type":"Polygon","coordinates":[[[77.50,28.70],[77.54,28.70],[77.54,28.74],[77.50,28.74],[77.50,28.70]]]}}
                                """.formatted(sfx)))
                .andExpect(status().isCreated())
                .andReturn();
        String projectAId = objectMapper.readTree(projARes.getResponse().getContentAsString()).get("id").asText();

        MvcResult projBRes = mockMvc.perform(post("/api/v1/projects/")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Audit Secondary Project %s","description":"No ProjectGeometry / IDOR test target",
                                "geojson_boundary":{"type":"Polygon","coordinates":[[[77.60,28.70],[77.62,28.70],[77.62,28.72],[77.60,28.72],[77.60,28.70]]]}}
                                """.formatted(sfx)))
                .andExpect(status().isCreated())
                .andReturn();
        String projectBId = objectMapper.readTree(projBRes.getResponse().getContentAsString()).get("id").asText();

        // Step 3 (Phase 1): Upload unassigned EC document & mock Qwen extraction
        JsonNode qwenPayload = objectMapper.readTree("""
                {
                  "project": {
                    "name": "Audit Highway Corridor",
                    "ec_number": "EC-2025-AUDIT-01",
                    "state": "Uttar Pradesh",
                    "district": "Ghaziabad"
                  },
                  "obligations": [
                    {
                      "category": "COMPENSATORY_AFFORESTATION",
                      "description": "Plant 5000 native saplings along corridor",
                      "target_quantity": 5000,
                      "unit": "SAPLINGS",
                      "deadline": "2026-12-31",
                      "source_page": 2,
                      "source_text": "Condition 4.1: Plant 5000 native saplings by 2026-12-31.",
                      "confidence": 0.92
                    },
                    {
                      "category": "VEGETATION_CONSERVATION",
                      "description": "Preserve riparian buffer zone",
                      "target_quantity": 10,
                      "unit": "HECTARES",
                      "deadline": "2027-06-30",
                      "source_page": 3,
                      "source_text": "Condition 5.2: Preserve riparian buffer zone.",
                      "confidence": 0.88
                    }
                  ],
                  "coordinates": [
                    {"raw_text": "28.70, 77.50", "latitude": 28.70, "longitude": 77.50, "source_crs": "EPSG:4326", "classification": "PROJECT_BOUNDARY_VERTEX", "source_page": 1},
                    {"raw_text": "28.70, 77.54", "latitude": 28.70, "longitude": 77.54, "source_crs": "EPSG:4326", "classification": "PROJECT_BOUNDARY_VERTEX", "source_page": 1},
                    {"raw_text": "28.74, 77.54", "latitude": 28.74, "longitude": 77.54, "source_crs": "EPSG:4326", "classification": "PROJECT_BOUNDARY_VERTEX", "source_page": 1},
                    {"raw_text": "28.74, 77.50", "latitude": 28.74, "longitude": 77.50, "source_crs": "EPSG:4326", "classification": "PROJECT_BOUNDARY_VERTEX", "source_page": 1}
                  ],
                  "missing_information": [],
                  "contradictions": []
                }
                """);
        when(qwenDocumentClient.extractDocument(anyString(), anyList())).thenReturn(qwenPayload);

        MockMultipartFile ecFile = new MockMultipartFile(
                "file", "ec-clearance.pdf", "application/pdf",
                buildSamplePdf("Environmental Clearance EC-2025-AUDIT-01 for Audit Highway Corridor. Condition 4.1: Plant 5000 native saplings by 2026-12-31."));
        MvcResult uploadRes = mockMvc.perform(multipart("/api/v1/documents/upload")
                        .file(ecFile)
                        .param("category", "ENVIRONMENTAL_CLEARANCE")
                        .param("async", "false")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isCreated())
                .andReturn();
        String docId = objectMapper.readTree(uploadRes.getResponse().getContentAsString()).get("document_id").asText();

        // Trigger sync processing -> REVIEW_PENDING
        mockMvc.perform(post("/api/v1/documents/" + docId + "/process")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processing_status").value("REVIEW_PENDING"));

        // Step 4 (Phase 1): Approve extracted obligations BEFORE document is linked to project
        MvcResult obsListRes = mockMvc.perform(get("/api/v1/documents/" + docId + "/obligations")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andReturn();
        JsonNode extObs = objectMapper.readTree(obsListRes.getResponse().getContentAsString());
        String extOb1Id = extObs.get(0).get("id").asText();
        String extOb2Id = extObs.get(1).get("id").asText();

        mockMvc.perform(post("/api/v1/obligations/" + extOb1Id + "/approve")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"notes\":\"Approved prior to project link\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewStatus").value("APPROVED"));

        mockMvc.perform(post("/api/v1/obligations/" + extOb2Id + "/approve")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"notes\":\"Approved second obligation\"}"))
                .andExpect(status().isOk());

        // Step 5 (BP-03 & BP-04): Confirm unassigned document onto Project A with GeoJSON boundary
        mockMvc.perform(post("/api/v1/projects/" + projectAId + "/documents/confirm")
                        .param("document_id", docId)
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "notes": "Confirm EC and promote boundary + obligations",
                                  "geojson_boundary": {
                                    "type": "Polygon",
                                    "coordinates": [[[77.50,28.70],[77.54,28.70],[77.54,28.74],[77.50,28.74],[77.50,28.70]]]
                                  }
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processing_status").value("APPROVED"))
                .andExpect(jsonPath("$.project_id").value(projectAId));

        // Verify BP-03: both obligations promoted with parsed deadline preserved!
        List<EnvironmentalObligation> promotedObs = obligationRepository.findByProjectIdOrderByCreatedAtDesc(UUID.fromString(projectAId));
        assertEquals(2, promotedObs.size(), "BP-03: Previously approved obligations must be promoted on confirm");
        assertTrue(promotedObs.stream().anyMatch(o -> o.getDeadline() != null && o.getDeadline().getYear() == 2026),
                "BP-03: Extracted deadline 2026-12-31 must be preserved on promoted obligation");
        String officialOb1Id = promotedObs.stream()
                .filter(o -> o.getDescription().contains("5000")).findFirst().orElseThrow().getId().toString();
        String officialOb2Id = promotedObs.stream()
                .filter(o -> o.getDescription().contains("riparian")).findFirst().orElseThrow().getId().toString();

        // Verify BP-04: APPROVED ProjectGeometry & ProjectGeometryVersion upserted!
        ProjectGeometry upsertedPg = projectGeometryRepository.findTopByProjectIdOrderByCreatedAtDesc(UUID.fromString(projectAId))
                .orElseThrow(() -> new AssertionError("BP-04: ProjectGeometry must be upserted on Phase 1 boundary approval"));
        assertEquals("APPROVED", upsertedPg.getStatus());
        assertNotNull(upsertedPg.getCurrentVersionId());
        assertEquals("PHASE1_DOCUMENT_APPROVAL",
                projectGeometryVersionRepository.findById(upsertedPg.getCurrentVersionId()).orElseThrow().getSourceType());

        // Step 6 (BP-08): Reject XXE KML and oversized (>10MB) KMZ zip-bomb
        MockMultipartFile xxeKml = new MockMultipartFile(
                "file", "evil.kml", "application/vnd.google-earth.kml+xml",
                "<?xml version=\"1.0\"?><!DOCTYPE foo [<!ENTITY xxe SYSTEM \"file:///etc/passwd\">]><kml><Placemark><name>&xxe;</name></Placemark></kml>"
                        .getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v1/projects/" + projectBId + "/geospatial/import")
                        .file(xxeKml)
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isBadRequest());

        byte[] bigKml = ("<kml>" + "A".repeat(10 * 1024 * 1024 + 1024) + "</kml>").getBytes(StandardCharsets.UTF_8);
        MockMultipartFile bombKmz = new MockMultipartFile(
                "file", "bomb.kmz", "application/vnd.google-earth.kmz", buildMinimalKmz("doc.kml", bigKml));
        mockMvc.perform(multipart("/api/v1/projects/" + projectBId + "/geospatial/import")
                        .file(bombKmz)
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isBadRequest());

        // Step 7 (BP-10): Do NOT fabricate polygon from non-boundary (REFERENCE_LOCATION) points
        // Also verifies BP-13: POST /geospatial/coordinates serializes cleanly without JTS recursion
        for (String pt : List.of("28.70, 77.50", "28.71, 77.51", "28.72, 77.50")) {
            mockMvc.perform(post("/api/v1/projects/" + projectBId + "/geospatial/coordinates")
                            .header("Authorization", "Bearer " + devToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"raw_coordinate_text\":\"%s\",\"classification\":\"REFERENCE_LOCATION\"}".formatted(pt)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.classification").value("REFERENCE_LOCATION"))
                    .andExpect(jsonPath("$.latitude").isNumber());
        }
        mockMvc.perform(post("/api/v1/projects/" + projectBId + "/geospatial/boundary/generate")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"geometry_type\":\"POLYGON\"}"))
                .andExpect(status().isBadRequest());

        // Step 8 (Phase 2): Confirm Project A geometry endpoint reports APPROVED
        mockMvc.perform(get("/api/v1/projects/" + projectAId + "/geospatial/geometries")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.geometry_status").value("APPROVED"));

        // Step 9 (BP-02): Project B has NO ProjectGeometry record -> baseline blocked!
        mockMvc.perform(post("/api/v1/projects/" + projectBId + "/spatial-baselines/")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"baseline_period_start\":\"2025-10-01\",\"baseline_period_end\":\"2025-12-31\"}"))
                .andExpect(status().isBadRequest());

        // Step 10 (BP-05): Baseline end date after project commencement date -> rejected!
        mockMvc.perform(post("/api/v1/projects/" + projectAId + "/spatial-baselines/")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"baseline_period_start":"2025-10-01","baseline_period_end":"2026-02-15","project_commencement_date":"2026-01-10"}
                                """))
                .andExpect(status().isBadRequest());

        // Step 11 (Phase 4): Search & acquire Sentinel-2 scene (mocked Copernicus)
        when(copernicusClient.searchScenes(any(), any(), any(), anyDouble()))
                .thenReturn(List.of(new SceneSummary("S2A_AUDIT_001", "2025-11-12T05:25:00Z", 3.2, "sentinel-2-l2a")));
        MvcResult satRes = mockMvc.perform(post("/api/v1/projects/" + projectAId + "/satellite/search")
                        .header("Authorization", "Bearer " + devToken)
                        .param("mission", "SENTINEL_2")
                        .param("start_date", "2025-10-01")
                        .param("end_date", "2025-12-31"))
                .andExpect(status().isOk())
                .andReturn();
        String obsId = objectMapper.readTree(satRes.getResponse().getContentAsString()).get(0).get("id").asText();

        doReturn(new NdviStats(0.66, 0.28, 0.89, 1))
                .when(copernicusClient).computeNdviStats(any(), any(), any(), anyDouble());
        doReturn("PNG_DATA".getBytes(StandardCharsets.UTF_8))
                .when(copernicusClient).fetchNdviOverlayPng(any(), any(), any(), anyDouble(), anyInt(), anyInt());

        mockMvc.perform(post("/api/v1/projects/" + projectAId + "/satellite/observations/" + obsId + "/acquire")
                        .header("Authorization", "Bearer " + devToken)
                        .param("async", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PROCESSED"));

        // Step 12 (Phase 3): Create valid pre-project baseline
        MvcResult baseRes = mockMvc.perform(post("/api/v1/projects/" + projectAId + "/spatial-baselines/")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"baseline_period_start":"2025-10-01","baseline_period_end":"2025-12-31","ec_approval_date":"2025-09-01","project_commencement_date":"2026-01-10"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.baseline.status").value("REVIEW_PENDING"))
                .andExpect(jsonPath("$.version.ndviMean").value(0.66))
                .andReturn();
        String baselineId = objectMapper.readTree(baseRes.getResponse().getContentAsString()).get("baseline").get("id").asText();

        // Step 13 (BP-01): Cross-project IDOR rejected across all baseline endpoints
        mockMvc.perform(get("/api/v1/projects/" + projectBId + "/spatial-baselines/" + baselineId)
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/projects/" + projectBId + "/spatial-baselines/" + baselineId + "/history")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/projects/" + projectBId + "/spatial-baselines/" + baselineId + "/submit")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/projects/" + projectBId + "/spatial-baselines/" + baselineId + "/approve")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/projects/" + projectBId + "/spatial-baselines/" + baselineId + "/reject")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isBadRequest());

        // Step 14 (BP-05 + RBAC): Developer cannot approve baseline; Authority approves; immutable afterwards
        mockMvc.perform(post("/api/v1/projects/" + projectAId + "/spatial-baselines/" + baselineId + "/approve")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/projects/" + projectAId + "/spatial-baselines/" + baselineId + "/approve")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
        mockMvc.perform(post("/api/v1/projects/" + projectAId + "/spatial-baselines/" + baselineId + "/submit")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/projects/" + projectAId + "/spatial-baselines/" + baselineId + "/approve")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isBadRequest());

        // Step 15 (Phase 5): Environmental Change Detection
        MvcResult chgRes = mockMvc.perform(post("/api/v1/projects/" + projectAId + "/environmental-changes")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Audit Q1 Change Detection",
                                "baselineId", baselineId,
                                "periodStart", "2026-01-15",
                                "periodEnd", "2026-03-31"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String changeId = objectMapper.readTree(chgRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/api/v1/projects/" + projectAId + "/environmental-changes/" + changeId + "/process")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentNdviOverride\":0.36,\"validPixelCoverageOverridePct\":88.0,\"cloudCoverOverridePct\":10.0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        mockMvc.perform(post("/api/v1/projects/" + projectAId + "/environmental-changes/" + changeId + "/approve")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/projects/" + projectAId + "/environmental-changes/" + changeId + "/approve")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewStatus").value("APPROVED"));

        // Step 16 (Phase 6 -> BP-06): Run Risk Intelligence & recalculate without duplicating child rows
        MvcResult riskRes = mockMvc.perform(post("/api/v1/projects/" + projectAId + "/risk-intelligence")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andReturn();
        UUID riskId = UUID.fromString(objectMapper.readTree(riskRes.getResponse().getContentAsString()).get("id").asText());

        int countOra = obligationRiskRepository.findByRiskAssessmentIdOrderByRiskScoreDesc(riskId).size();
        int countLinks = riskEvidenceLinkRepository.findByRiskAssessmentId(riskId).size();
        int countMetrics = fulfilmentMetricRepository.findByRiskAssessmentId(riskId).size();
        int countFactors = riskFactorRepository.findByRiskAssessmentIdOrderByContributionScoreDesc(riskId).size();
        int countRecs = riskRecommendationRepository.findByRiskAssessmentId(riskId).size();

        mockMvc.perform(post("/api/v1/projects/" + projectAId + "/risk-intelligence/" + riskId + "/calculate")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isOk());

        assertEquals(countOra, obligationRiskRepository.findByRiskAssessmentIdOrderByRiskScoreDesc(riskId).size(), "BP-06: ORA rows must not duplicate");
        assertEquals(countLinks, riskEvidenceLinkRepository.findByRiskAssessmentId(riskId).size(), "BP-06: Evidence link rows must not duplicate");
        assertEquals(countMetrics, fulfilmentMetricRepository.findByRiskAssessmentId(riskId).size(), "BP-06: Fulfilment metric rows must not duplicate");
        assertEquals(countFactors, riskFactorRepository.findByRiskAssessmentIdOrderByContributionScoreDesc(riskId).size(), "BP-06: Risk factor rows must not duplicate");
        assertEquals(countRecs, riskRecommendationRepository.findByRiskAssessmentId(riskId).size(), "BP-06: Recommendation rows must not duplicate");

        // Step 18 (Phase 7): Field inspection + real local storage evidence upload + validation + verify
        MvcResult insRes = mockMvc.perform(post("/api/v1/projects/" + projectAId + "/field-inspections")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Verify Sapling Plantation","priority":"HIGH","obligationId":"%s","targetLat":28.72,"targetLng":77.52}
                                """.formatted(officialOb1Id)))
                .andExpect(status().isCreated())
                .andReturn();
        String inspectionId = objectMapper.readTree(insRes.getResponse().getContentAsString()).get("id").asText();

        MockMultipartFile evidenceImg = new MockMultipartFile(
                "file", "site-photo.png", "image/png",
                new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4});
        MvcResult evRes = mockMvc.perform(multipart("/api/v1/evidence/upload")
                        .file(evidenceImg)
                        .param("project_id", projectAId)
                        .param("obligation_id", officialOb1Id)
                        .param("evidence_type", "FIELD_PHOTO")
                        .param("lat", "28.72")
                        .param("lng", "77.52")
                        .header("Authorization", "Bearer " + officerToken))
                .andExpect(status().isCreated())
                .andReturn();
        String evId = objectMapper.readTree(evRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/api/v1/evidence/" + evId + "/validate")
                        .param("inspectionId", inspectionId)
                        .header("Authorization", "Bearer " + officerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sha256Verified").value(true))
                .andExpect(jsonPath("$.withinApprovedBoundary").value(true));

        mockMvc.perform(post("/api/v1/evidence/" + evId + "/authority-review")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"VERIFIED\",\"comments\":\"Illegal dev attempt\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/evidence/" + evId + "/authority-review")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"VERIFIED\",\"comments\":\"Authority verified\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verification_status").value("VERIFIED"));

        // Step 17 (BP-07): Verify obligation-scoped evidence linking on risk recalculation
        mockMvc.perform(post("/api/v1/projects/" + projectAId + "/risk-intelligence/" + riskId + "/calculate")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isOk());

        MvcResult riskObsRes = mockMvc.perform(get("/api/v1/projects/" + projectAId + "/risk-intelligence/" + riskId + "/obligations")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode riskObs = objectMapper.readTree(riskObsRes.getResponse().getContentAsString());
        for (JsonNode ro : riskObs) {
            if (officialOb1Id.equals(ro.get("obligationId").asText())) {
                assertEquals("SUFFICIENT", ro.get("evidenceSufficiency").asText(), "BP-07: ob1 linked evidence must count as SUFFICIENT");
            } else if (officialOb2Id.equals(ro.get("obligationId").asText())) {
                // ob2 only has Phase 5 change assessment link, NOT ob1's FIELD_PHOTO
                assertTrue(riskEvidenceLinkRepository.findByRiskAssessmentIdAndObligationId(riskId, UUID.fromString(officialOb2Id)).stream()
                        .noneMatch(l -> evId.equals(l.getEvidenceId())),
                        "BP-07: ob2 must NOT inherit ob1's unrelated field photo evidence");
            }
        }

        // Step 19 (Phase 8): Compliance Decision Engine + RBAC + PDF magic bytes
        MvcResult compRes = mockMvc.perform(post("/api/v1/projects/" + projectAId + "/compliance-decisions")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andReturn();
        String compId = objectMapper.readTree(compRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/api/v1/projects/" + projectAId + "/compliance-decisions/" + compId + "/decide")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decisionStatus\":\"APPROVED\",\"comments\":\"Unauthorized\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/projects/" + projectAId + "/compliance-decisions/" + compId + "/decide")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decisionStatus\":\"APPROVED\",\"comments\":\"Authority signed off\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.decisionStatus").value("APPROVED"));

        byte[] compPdf = mockMvc.perform(get("/api/v1/projects/" + projectAId + "/compliance-decisions/" + compId + "/report.pdf")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertTrue(new String(compPdf, 0, 5, StandardCharsets.US_ASCII).startsWith("%PDF-"), "Phase 8 PDF must have %PDF- header");

        // Step 20 (Phase 9 Reports): Generate, submit, approve, download PDF
        MvcResult repRes = mockMvc.perform(post("/api/v1/reports/generate")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"projectId":"%s","reportType":"COMPLETE_PROJECT","title":"Audit Complete Report"}
                                """.formatted(projectAId)))
                .andExpect(status().isCreated())
                .andReturn();
        String reportId = objectMapper.readTree(repRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/api/v1/reports/" + reportId + "/submit-review")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/reports/" + reportId + "/approve")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/reports/" + reportId + "/approve")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk());

        byte[] repPdf = mockMvc.perform(get("/api/v1/reports/" + reportId + "/download")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertTrue(new String(repPdf, 0, 5, StandardCharsets.US_ASCII).startsWith("%PDF-"), "Phase 9 Report PDF must have %PDF- header");

        // Step 21 (Phase 9 Communications -> BP-11): Lifecycle state guards & honest delivery status
        MvcResult deptRes = mockMvc.perform(post("/api/v1/departments")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"State Forest Dept\",\"departmentCode\":\"SFD-" + sfx + "\",\"category\":\"FOREST\",\"officialEmail\":\"sfd@gov.in\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String deptId = objectMapper.readTree(deptRes.getResponse().getContentAsString()).get("id").asText();

        MvcResult commRes = mockMvc.perform(post("/api/v1/communications")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"projectId":"%s","departmentId":"%s","attachedReportId":"%s","letterType":"MONITORING_REPORT","subject":"Audit Notice","messageBody":"Attached compliance report.","statutoryNotice":true}
                                """.formatted(projectAId, deptId, reportId)))
                .andExpect(status().isCreated())
                .andReturn();
        String commId = objectMapper.readTree(commRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/api/v1/communications/" + commId + "/submit")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/communications/" + commId + "/approve")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/communications/" + commId + "/dispatch")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISPATCHED"));

        assertTrue(deliveryLogRepository.findByCommunicationIdOrderByCreatedAtDesc(UUID.fromString(commId)).stream()
                .anyMatch(l -> "IN_APP".equals(l.getChannel()) && "DISPATCHED_IN_APP".equals(l.getDeliveryStatus())),
                "BP-11: In-app delivery log must use DISPATCHED_IN_APP, not DELIVERED");

        // Re-submit, re-approve, re-dispatch must all fail with 400
        mockMvc.perform(post("/api/v1/communications/" + commId + "/submit")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/communications/" + commId + "/approve")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/communications/" + commId + "/dispatch")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isBadRequest());

        // Step 22 (Phase 9 Letter PDF): Verify %PDF- header
        byte[] letterPdf = mockMvc.perform(get("/api/v1/communications/" + commId + "/letter.pdf")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertTrue(new String(letterPdf, 0, 5, StandardCharsets.US_ASCII).startsWith("%PDF-"), "Phase 9 Letter PDF must have %PDF- header");

        // Step 23 (Phase 10 Digital Twin): Honest NOT_AVAILABLE before tender milestone, then register & snapshot
        MvcResult lcBefore = mockMvc.perform(get("/api/v1/digital-twin/projects/" + projectAId + "/lifecycle")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isOk())
                .andReturn();
        String lcBeforeStr = lcBefore.getResponse().getContentAsString();
        assertTrue(lcBeforeStr.contains("NOT_AVAILABLE"), "Phase 10: Tender track must honestly report NOT_AVAILABLE before registration");

        mockMvc.perform(post("/api/v1/digital-twin/projects/" + projectAId + "/lifecycle-events")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tenderId":"TND-%s","lifecycleTrack":"TENDER","lifecycleType":"PROCUREMENT","eventType":"TENDER_AWARDED","eventTitle":"Tender Awarded","eventDescription":"Awarded to EPC contractor","status":"COMPLETED"}
                                """.formatted(sfx)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/digital-twin/projects/" + projectAId + "/snapshots")
                        .param("label", "Post-Audit Snapshot")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/digital-twin/projects/" + projectAId)
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.project.name").value("Audit Highway Corridor " + sfx));
        mockMvc.perform(get("/api/v1/digital-twin/projects/" + projectAId + "/spatial-layers")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/digital-twin/projects/" + projectAId + "/environmental-history")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isOk());

        // Step 24 (Cross-Phase Tenant Isolation): Org B receives 403 across Phases 1-10
        for (String url : List.of(
                "/api/v1/documents/" + docId,
                "/api/v1/projects/" + projectAId + "/geospatial/geometries",
                "/api/v1/projects/" + projectAId + "/spatial-baselines/",
                "/api/v1/projects/" + projectAId + "/satellite/observations",
                "/api/v1/projects/" + projectAId + "/environmental-changes",
                "/api/v1/projects/" + projectAId + "/risk-intelligence",
                "/api/v1/projects/" + projectAId + "/evidence-vault",
                "/api/v1/projects/" + projectAId + "/compliance-decisions",
                "/api/v1/reports/" + reportId,
                "/api/v1/communications/" + commId + "/letter.pdf",
                "/api/v1/digital-twin/projects/" + projectAId
        )) {
            mockMvc.perform(get(url).header("Authorization", "Bearer " + rivalToken))
                    .andExpect(status().isForbidden());
        }
    }
}
