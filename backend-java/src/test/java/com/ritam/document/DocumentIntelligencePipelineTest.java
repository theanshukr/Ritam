package com.ritam.document;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ritam.integration.ai.PaddleOcrClient;
import com.ritam.integration.ai.PaddleOcrClient.OcrResult;
import com.ritam.integration.ai.QwenDocumentClient;
import com.ritam.integration.copernicus.CopernicusClient;
import com.ritam.storage.ObjectStorageService;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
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

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DocumentIntelligencePipelineTest {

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

    private final Map<String, byte[]> inMemoryMinio = new ConcurrentHashMap<>();

    @BeforeEach
    void setupStorage() {
        when(storageService.upload(anyString(), any(), any())).thenAnswer(inv -> {
            String key = inv.getArgument(0);
            byte[] data = inv.getArgument(1);
            inMemoryMinio.put(key, data);
            return "http://localhost:9000/ritam-evidence/" + key;
        });
        when(storageService.download(anyString())).thenAnswer(inv -> {
            String key = inv.getArgument(0);
            return new ByteArrayInputStream(inMemoryMinio.getOrDefault(key, new byte[0]));
        });
    }

    private String registerToken(String email, String role, String org) throws Exception {
        String body = """
                {"email":"%s","password":"Password123!","full_name":"Reviewer","role":"%s","organization_name":"%s"}
                """.formatted(email, role, org);
        MvcResult res = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("access_token").asText();
    }

    private byte[] createDigitalPdf() throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 11);
                cs.newLineAtOffset(40, 750);
                cs.showText("Ministry of Environment Environmental Clearance No. EC-2026-DEL-01.");
                cs.newLineAtOffset(0, -18);
                cs.showText("Project: Ganga Expressway Green Corridor. Tender Holder: UPEIDA. Coordinates: 28°42'15.0\"N, 77°30'10.0\"E.");
                cs.newLineAtOffset(0, -18);
                cs.showText("Condition 1: Plant 5000 native saplings with 75% survival over 3 years.");
                cs.endText();
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    private byte[] createScannedImagePdf() throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            BufferedImage img = new BufferedImage(400, 120, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = img.createGraphics();
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, 400, 120);
            g.setColor(Color.BLACK);
            g.drawString("SCANNED EC ANNEXURE", 20, 50);
            g.dispose();

            var pdImage = LosslessFactory.createFromImage(doc, img);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.drawImage(pdImage, 40, 600, 300, 90);
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    @Test
    void endToEndDigitalAndScannedDocumentPipelineWithApprovalAndTenantIsolation() throws Exception {
        String authorityToken = registerToken("auth@ec.org", "AUTHORITY", "EcoOrg");
        String otherOrgToken = registerToken("other@rival.org", "DEVELOPER", "RivalOrg");

        // Create Project
        MvcResult projRes = mockMvc.perform(post("/api/v1/projects/")
                        .header("Authorization", "Bearer " + authorityToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Ganga Green Corridor","description":"EC Project",
                                "geojson_boundary":{"type":"Polygon","coordinates":[[[77.49,28.69],[77.51,28.69],[77.51,28.71],[77.49,28.71],[77.49,28.69]]]}}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String projectId = objectMapper.readTree(projRes.getResponse().getContentAsString()).get("id").asText();

        JsonNode mockQwenJson = objectMapper.readTree("""
                {
                  "project": {
                    "name": "Ganga Expressway Green Corridor",
                    "developer": "GreenInfra Ltd",
                    "tender_holder": "UPEIDA",
                    "state": "Uttar Pradesh",
                    "district": "Meerut",
                    "project_area": 120.5,
                    "project_area_unit": "HECTARES"
                  },
                  "geography": {
                    "coordinate_reference_system": "EPSG:4326",
                    "datum": "WGS84",
                    "coordinates": [
                      {"raw_coordinate_text":"28.7041, 77.5028","latitude":28.7041,"longitude":77.5028,"classification":"PROJECT_CENTRE","source_page":1,"source_text":"Centre 28.7041, 77.5028"}
                    ]
                  },
                  "vegetation": {"permitted_tree_felling": 120, "compensatory_plantation": 5000, "required_survival_percentage": 75.0},
                  "deadlines": [{"label":"Plantation Deadline","date_iso":"2027-06-30","original_text":"30 June 2027","source_page":1}],
                  "obligations": [
                    {
                      "category": "COMPENSATORY_AFFORESTATION",
                      "description": "Plant 5000 native saplings along corridor",
                      "required_action": "Plantation",
                      "target_quantity": 5000,
                      "unit": "TREES",
                      "deadline": "2027-06-30",
                      "regulatory_reference": "EC-Clause-4(i)",
                      "source_page": 1,
                      "source_text": "Condition 1: Plant 5000 native saplings",
                      "confidence": 0.92
                    },
                    {
                      "category": "TREE_SURVIVAL",
                      "description": "Maintain 75% survival over 3 years",
                      "required_action": "Monitoring",
                      "target_quantity": 75,
                      "unit": "PERCENT",
                      "regulatory_reference": "EC-Clause-4(ii)",
                      "source_page": 1,
                      "source_text": "75% survival over 3 years",
                      "confidence": 0.88
                    }
                  ],
                  "missing_information": ["Contractor name"],
                  "contradictions": [{"field":"project.area","statements":["120.5 ha","125.0 ha"],"pages":[1,2]}]
                }
                """);
        when(qwenDocumentClient.extractDocument(anyString(), anyList())).thenReturn(mockQwenJson);

        // 1. Upload & process Digital PDF (PDFBox must NOT call PaddleOCR)
        MockMultipartFile digitalPdf = new MockMultipartFile("file", "ec_digital.pdf", "application/pdf", createDigitalPdf());
        MvcResult upRes = mockMvc.perform(multipart("/api/v1/documents/upload")
                        .file(digitalPdf)
                        .param("project_id", projectId)
                        .param("category", "ENVIRONMENTAL_CLEARANCE")
                        .param("async", "false")
                        .header("Authorization", "Bearer " + authorityToken))
                .andExpect(status().isCreated())
                .andReturn();
        String docId = objectMapper.readTree(upRes.getResponse().getContentAsString()).get("document_id").asText();

        mockMvc.perform(post("/api/v1/documents/" + docId + "/process")
                        .header("Authorization", "Bearer " + authorityToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processing_status").value("REVIEW_PENDING"));

        verify(paddleOcrClient, never()).extractPageImage(any(), anyString(), anyInt(), anyString());

        // 2. Tenant Isolation: RivalOrg gets 403
        mockMvc.perform(get("/api/v1/documents/" + docId + "/extraction")
                        .header("Authorization", "Bearer " + otherOrgToken))
                .andExpect(status().isForbidden());

        // 3. Verify pages, DMS + decimal coordinates, and 2 independent obligations
        mockMvc.perform(get("/api/v1/documents/" + docId + "/pages").header("Authorization", "Bearer " + authorityToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].extractionMethod").value("PDFBOX_DIGITAL"));

        mockMvc.perform(get("/api/v1/documents/" + docId + "/coordinates").header("Authorization", "Bearer " + authorityToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        MvcResult obsRes = mockMvc.perform(get("/api/v1/documents/" + docId + "/obligations").header("Authorization", "Bearer " + authorityToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andReturn();
        JsonNode obsArr = objectMapper.readTree(obsRes.getResponse().getContentAsString());
        String ob1Id = obsArr.get(0).get("id").asText();
        String ob2Id = obsArr.get(1).get("id").asText();

        // 4. Edit project info, approve ob1, reject ob2, and confirm geometry + final approval
        mockMvc.perform(put("/api/v1/documents/" + docId + "/extraction")
                        .header("Authorization", "Bearer " + authorityToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"contractor\":\"Highway Builders Pvt Ltd\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contractor").value("Highway Builders Pvt Ltd"));

        mockMvc.perform(post("/api/v1/obligations/" + ob1Id + "/approve")
                        .header("Authorization", "Bearer " + authorityToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewStatus").value("APPROVED"))
                .andExpect(jsonPath("$.promotedObligationId").isNotEmpty());

        mockMvc.perform(post("/api/v1/obligations/" + ob2Id + "/reject")
                        .header("Authorization", "Bearer " + authorityToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"notes\":\"Superseded by clause 5\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewStatus").value("REJECTED"));

        mockMvc.perform(post("/api/v1/documents/" + docId + "/approve")
                        .header("Authorization", "Bearer " + authorityToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"notes":"Authoritative approval","geojson_boundary":{"type":"Polygon","coordinates":[[[77.50,28.70],[77.52,28.70],[77.52,28.72],[77.50,28.72],[77.50,28.70]]]}}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processing_status").value("APPROVED"));

        // 5. Upload & process Scanned PDF (MUST route to PaddleOCR!)
        when(paddleOcrClient.extractPageImage(any(), anyString(), eq(1), anyString()))
                .thenReturn(new OcrResult("Scanned EC Page 1 Plantation 2000 trees", 0.91,
                        List.of(Map.of("text", "Scanned EC Page 1", "confidence", 0.91)), false));

        MockMultipartFile scannedPdf = new MockMultipartFile("file", "ec_scanned.pdf", "application/pdf", createScannedImagePdf());
        MvcResult scanUp = mockMvc.perform(multipart("/api/v1/documents/upload")
                        .file(scannedPdf)
                        .param("project_id", projectId)
                        .param("async", "false")
                        .header("Authorization", "Bearer " + authorityToken))
                .andExpect(status().isCreated())
                .andReturn();
        String scanDocId = objectMapper.readTree(scanUp.getResponse().getContentAsString()).get("document_id").asText();

        mockMvc.perform(post("/api/v1/documents/" + scanDocId + "/process")
                        .header("Authorization", "Bearer " + authorityToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processing_status").value("REVIEW_PENDING"));

        verify(paddleOcrClient, times(1)).extractPageImage(any(), eq(scanDocId), eq(1), anyString());
    }
}
