package com.ritam.geospatial;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ritam.integration.ai.PaddleOcrClient;
import com.ritam.integration.ai.QwenDocumentClient;
import com.ritam.integration.copernicus.CopernicusClient;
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

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GeospatialWorkflowIntegrationTest {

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
                                {"email":"%s","password":"Password123!","full_name":"GIS Lead","role":"%s","organization_name":"%s"}
                                """.formatted(email, role, org)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("access_token").asText();
    }

    @Test
    void completeGeospatialImportValidationRevisionAndApprovalWorkflow() throws Exception {
        String authToken = registerToken("gis@alpha.org", "AUTHORITY", "AlphaGeo");
        String rivalToken = registerToken("gis@beta.org", "DEVELOPER", "BetaGeo");

        MvcResult projRes = mockMvc.perform(post("/api/v1/projects/")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Phase 2 GIS Corridor","description":"GIS Test",
                                "geojson_boundary":{"type":"Polygon","coordinates":[[[77.50,28.70],[77.51,28.70],[77.51,28.71],[77.50,28.71],[77.50,28.70]]]}}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String projectId = objectMapper.readTree(projRes.getResponse().getContentAsString()).get("id").asText();

        // Tenant isolation check
        mockMvc.perform(get("/api/v1/projects/" + projectId + "/geospatial/geometries")
                        .header("Authorization", "Bearer " + rivalToken))
                .andExpect(status().isForbidden());

        // 1. Add manual UTM & DMS coordinates and generate boundary
        mockMvc.perform(post("/api/v1/projects/" + projectId + "/geospatial/coordinates")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"raw_coordinate_text\":\"43N 744512 3177821\",\"classification\":\"PROJECT_BOUNDARY_VERTEX\"}"))
                .andExpect(status().isCreated());

        // 2. Import GeoJSON
        MockMultipartFile geojsonFile = new MockMultipartFile("file", "boundary.geojson", "application/json",
                "{\"type\":\"Polygon\",\"coordinates\":[[[77.50,28.70],[77.52,28.70],[77.52,28.72],[77.50,28.72],[77.50,28.70]]]}".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v1/projects/" + projectId + "/geospatial/import")
                        .file(geojsonFile)
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.import_format").value("GEOJSON"));

        // 3. Import KML
        String kml = "<kml><Document><Placemark><Polygon><outerBoundaryIs><LinearRing><coordinates>77.50,28.70,0 77.53,28.70,0 77.53,28.73,0 77.50,28.73,0 77.50,28.70,0</coordinates></LinearRing></outerBoundaryIs></Polygon></Placemark></Document></kml>";
        MockMultipartFile kmlFile = new MockMultipartFile("file", "boundary.kml", "application/vnd.google-earth.kml+xml", kml.getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v1/projects/" + projectId + "/geospatial/import")
                        .file(kmlFile)
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.import_format").value("KML"));

        // 4. Import KMZ
        ByteArrayOutputStream kmzOut = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(kmzOut)) {
            zos.putNextEntry(new ZipEntry("doc.kml"));
            zos.write(kml.getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        MockMultipartFile kmzFile = new MockMultipartFile("file", "boundary.kmz", "application/vnd.google-earth.kmz", kmzOut.toByteArray());
        mockMvc.perform(multipart("/api/v1/projects/" + projectId + "/geospatial/import")
                        .file(kmzFile)
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.import_format").value("KMZ"));

        // 5. Manual boundary edit -> submit -> reject -> edit -> submit -> approve
        mockMvc.perform(put("/api/v1/projects/" + projectId + "/geospatial/boundary")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"source_crs":"EPSG:4326","source_type":"MANUAL_EDIT",
                                "geometry":{"type":"Polygon","coordinates":[[[77.50,28.70],[77.54,28.70],[77.54,28.74],[77.50,28.74],[77.50,28.70]]]}}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version_number").value(4));

        mockMvc.perform(post("/api/v1/projects/" + projectId + "/geospatial/boundary/submit")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"));

        mockMvc.perform(post("/api/v1/projects/" + projectId + "/geospatial/boundary/reject")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rejection_reason\":\"Adjust eastern vertex\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));

        mockMvc.perform(post("/api/v1/projects/" + projectId + "/geospatial/boundary/approve")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        // 6. Verify revision history
        MvcResult histRes = mockMvc.perform(get("/api/v1/projects/" + projectId + "/geospatial/boundary/history")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode hist = objectMapper.readTree(histRes.getResponse().getContentAsString());
        assertThat(hist.get("versions").size()).isEqualTo(4);
        assertThat(hist.get("reviews").size()).isEqualTo(3);
    }
}
