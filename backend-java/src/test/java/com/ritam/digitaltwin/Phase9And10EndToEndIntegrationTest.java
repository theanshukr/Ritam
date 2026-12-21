package com.ritam.digitaltwin;

import com.fasterxml.jackson.databind.ObjectMapper;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase9And10EndToEndIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private EnvironmentalObligationRepository obligationRepository;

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
    void testPhase9ReportingCommunicationAndPhase10DigitalTwinEndToEnd() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String authToken = registerToken("auth910-" + suffix + "@ritam.gov.in", "AUTHORITY", "Org910-" + suffix);
        String devToken = registerToken("dev910-" + suffix + "@ritam.org", "DEVELOPER", "Org910-" + suffix);
        String rivalToken = registerToken("rival910-" + suffix + "@other.org", "DEVELOPER", "Rival910-" + suffix);

        // Create Project
        MvcResult projRes = mockMvc.perform(post("/api/v1/projects/")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Phase 9-10 Twin Corridor %s","description":"Full 1-10 E2E",
                                "geojson_boundary":{"type":"Polygon","coordinates":[[[77.50,28.70],[77.54,28.70],[77.54,28.74],[77.50,28.74],[77.50,28.70]]]}}
                                """.formatted(suffix)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID projectId = UUID.fromString(objectMapper.readTree(projRes.getResponse().getContentAsString()).get("id").asText());
        Project project = projectRepository.findById(projectId).orElseThrow();

        obligationRepository.save(EnvironmentalObligation.builder()
                .projectId(projectId).organizationId(project.getOrganizationId())
                .category(ObligationCategory.WATER_CONSERVATION)
                .description("Maintain recharge zone")
                .requiredTarget(1.0).targetUnit("UNITS")
                .deadline(OffsetDateTime.now().plusDays(30))
                .status(ObligationStatus.PENDING).build());

        // Phase 8 Compliance Decision -> Authority Approve -> triggers Phase 9 Notification
        MvcResult compRes = mockMvc.perform(post("/api/v1/projects/" + projectId + "/compliance-decisions")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andReturn();
        String compId = objectMapper.readTree(compRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/api/v1/projects/" + projectId + "/compliance-decisions/" + compId + "/decide")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decisionStatus\":\"APPROVED\",\"comments\":\"Approved for reporting\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/notifications").param("projectId", projectId.toString())
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].category").value("COMPLIANCE_DECISION_APPROVED"));

        // Phase 9: Report Generation, PDF Download, Approval & Immutability
        MvcResult repRes = mockMvc.perform(post("/api/v1/reports/generate")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "projectId", projectId.toString(),
                                "reportType", "COMPLETE_PROJECT_REPORT",
                                "title", "Comprehensive Environmental Record"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.versionNumber").value(1))
                .andReturn();
        String reportId = objectMapper.readTree(repRes.getResponse().getContentAsString()).get("id").asText();

        MvcResult pdfRes = mockMvc.perform(get("/api/v1/reports/" + reportId + "/download")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(new String(pdfRes.getResponse().getContentAsByteArray(), 0, 5).startsWith("%PDF-"));

        // Developer cannot approve report
        mockMvc.perform(post("/api/v1/reports/" + reportId + "/approve")
                        .header("Authorization", "Bearer " + devToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/reports/" + reportId + "/approve")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comments\":\"Verified official report\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewStatus").value("APPROVED"));

        // Approved report is immutable
        mockMvc.perform(post("/api/v1/reports/" + reportId + "/reject")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isBadRequest());

        // Phase 9: Department & Communication Workflow
        MvcResult deptRes = mockMvc.perform(post("/api/v1/departments")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "State Forest Dept",
                                "departmentCode", "SFD-" + suffix,
                                "category", "FORESTRY",
                                "officialEmail", "forest@gov.in"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String deptId = objectMapper.readTree(deptRes.getResponse().getContentAsString()).get("id").asText();

        MvcResult commRes = mockMvc.perform(post("/api/v1/communications")
                        .header("Authorization", "Bearer " + devToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "projectId", projectId.toString(),
                                "departmentId", deptId,
                                "attachedReportId", reportId,
                                "letterType", "MONITORING_REPORT",
                                "subject", "Official Compliance Report Submission",
                                "messageBody", "Attached is the approved report.",
                                "statutoryNotice", false
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andReturn();
        String commId = objectMapper.readTree(commRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/api/v1/communications/" + commId + "/approve")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        mockMvc.perform(post("/api/v1/communications/" + commId + "/dispatch")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISPATCHED"));

        mockMvc.perform(post("/api/v1/communications/" + commId + "/acknowledge")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"responseText\":\"Received by department\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESPONSE_RECEIVED"));

        // Phase 10: Environmental Digital Twin & 2-Track Lifecycle Graph
        mockMvc.perform(get("/api/v1/digital-twin/projects/" + projectId + "/lifecycle")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tenderTrack[0].status").value("NOT_AVAILABLE"))
                .andExpect(jsonPath("$.environmentalTrack.length()").value(4)); // Obligations, Compliance, Report, Communication

        mockMvc.perform(post("/api/v1/digital-twin/projects/" + projectId + "/lifecycle-events")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "tenderId", "TND-2026-01",
                                "lifecycleTrack", "TENDER",
                                "lifecycleType", "PROCUREMENT",
                                "eventType", "TENDER_AWARDED",
                                "eventTitle", "Tender Awarded",
                                "occurredAt", OffsetDateTime.now().minusDays(20).toString(),
                                "status", "COMPLETED"
                        ))))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/digital-twin/projects/" + projectId)
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reportingAndCommunication.reportsApproved").value(1))
                .andExpect(jsonPath("$.reportingAndCommunication.acknowledgedCount").value(1));

        mockMvc.perform(post("/api/v1/digital-twin/projects/" + projectId + "/snapshots")
                        .header("Authorization", "Bearer " + authToken))
                .andExpect(status().isCreated());

        // Tenant isolation
        mockMvc.perform(get("/api/v1/digital-twin/projects/" + projectId)
                        .header("Authorization", "Bearer " + rivalToken))
                .andExpect(status().isForbidden());
    }
}
