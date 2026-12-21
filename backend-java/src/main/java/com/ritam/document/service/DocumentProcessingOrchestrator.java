package com.ritam.document.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ritam.document.entity.*;
import com.ritam.document.repository.*;
import com.ritam.integration.ai.QwenDocumentClient;
import com.ritam.storage.ObjectStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentProcessingOrchestrator {

    private final ProjectDocumentRepository documentRepository;
    private final DocumentPageRepository pageRepository;
    private final DocumentProcessingJobRepository jobRepository;
    private final DocumentExtractionRepository extractionRepository;
    private final ExtractedProjectInformationRepository projectInfoRepository;
    private final ExtractedObligationRepository extractedObligationRepository;
    private final ObjectStorageService storageService;
    private final PdfDocumentProcessor pdfProcessor;
    private final QwenDocumentClient qwenClient;
    private final GeospatialIntelligenceService geoEngine;
    private final ObjectMapper objectMapper;

    @Async
    public void processAsync(UUID documentId) {
        processDocumentSync(documentId);
    }

    @Transactional
    public void processDocumentSync(UUID documentId) {
        ProjectDocument doc = documentRepository.findById(documentId)
                .orElseThrow(() -> new IllegalArgumentException("Document not found: " + documentId));

        long startMs = System.currentTimeMillis();
        List<String> logs = new ArrayList<>();
        int attempt = jobRepository.findTopByDocumentIdOrderByCreatedAtDesc(documentId)
                .map(j -> j.getAttemptCount() + (j.getStatus() == DocumentProcessingStatus.FAILED ? 1 : 0))
                .orElse(1);

        DocumentProcessingJob job = jobRepository.save(DocumentProcessingJob.builder()
                .documentId(documentId)
                .status(DocumentProcessingStatus.QUEUED)
                .attemptCount(attempt)
                .startedAt(OffsetDateTime.now())
                .processingLogsJson(logs)
                .build());

        try {
            updateStatus(doc, job, DocumentProcessingStatus.EXTRACTING_TEXT, logs, "Downloading document stream from MinIO");
            byte[] fileBytes;
            try (InputStream is = storageService.download(doc.getObjectKey())) {
                fileBytes = is.readAllBytes();
            }

            List<DocumentPage> pages;
            String filename = doc.getOriginalFilename().toLowerCase();
            if (filename.endsWith(".pdf")) {
                updateStatus(doc, job, DocumentProcessingStatus.OCR_PROCESSING, logs, "Running PDFBox + PaddleOCR page extraction");
                pageRepository.deleteByDocumentId(documentId);
                pages = pageRepository.saveAll(pdfProcessor.processPdf(documentId, fileBytes));
            } else {
                String textContent = new String(fileBytes, StandardCharsets.UTF_8);
                pageRepository.deleteByDocumentId(documentId);
                pages = pageRepository.saveAll(List.of(DocumentPage.builder()
                        .documentId(documentId)
                        .pageNumber(1)
                        .extractionMethod("PLAIN_TEXT")
                        .rawText(textContent)
                        .normalizedText(textContent)
                        .ocrConfidence(1.0)
                        .build()));
            }
            doc.setPageCount(pages.size());

            updateStatus(doc, job, DocumentProcessingStatus.AI_ANALYSIS, logs, "Sending normalized pages to Qwen Document Intelligence");
            List<Map<String, Object>> pagePayloads = pages.stream()
                    .map(p -> Map.<String, Object>of(
                            "page_number", p.getPageNumber(),
                            "text", p.getNormalizedText() != null ? p.getNormalizedText() : "",
                            "extraction_method", p.getExtractionMethod(),
                            "ocr_confidence", p.getOcrConfidence() != null ? p.getOcrConfidence() : 0.0
                    ))
                    .toList();

            JsonNode qwenResult = qwenClient.extractDocument(documentId.toString(), pagePayloads);

            Map<String, Object> rawMap = objectMapper.convertValue(qwenResult, new TypeReference<>() {});
            List<String> missingInfo = extractStringList(qwenResult.path("missing_information"));
            List<Map<String, Object>> contradictions = extractObjectList(qwenResult.path("contradictions"));

            double avgOcrConf = pages.stream()
                    .mapToDouble(p -> p.getOcrConfidence() != null ? p.getOcrConfidence() : 0.5)
                    .average().orElse(0.5);

            DocumentExtraction extraction = extractionRepository.save(DocumentExtraction.builder()
                    .documentId(documentId)
                    .organizationId(doc.getOrganizationId())
                    .modelId("Qwen/Qwen3-VL-2B-Instruct")
                    .rawJson(rawMap)
                    .missingInformationJson(missingInfo)
                    .contradictionsJson(contradictions)
                    .overallConfidence(Math.round(avgOcrConf * 100.0) / 100.0)
                    .reviewStatus("PENDING_REVIEW")
                    .build());

            persistProjectInformation(doc, extraction, qwenResult);
            persistExtractedObligations(doc, extraction, qwenResult, avgOcrConf);

            updateStatus(doc, job, DocumentProcessingStatus.GEO_EXTRACTION, logs, "Running Geospatial Intelligence Engine");
            geoEngine.extractValidateAndStructure(doc, extraction, pages, qwenResult);

            updateStatus(doc, job, DocumentProcessingStatus.VALIDATING, logs, "Validating extracted fields and traceability");
            doc.setProcessingStatus(DocumentProcessingStatus.REVIEW_PENDING);
            documentRepository.save(doc);

            job.setStatus(DocumentProcessingStatus.REVIEW_PENDING);
            job.setCompletedAt(OffsetDateTime.now());
            job.setDurationMs(System.currentTimeMillis() - startMs);
            logs.add("Processing completed; awaiting human review.");
            job.setProcessingLogsJson(logs);
            jobRepository.save(job);
        } catch (Exception ex) {
            log.error("Document processing failed for {}: {}", documentId, ex.getMessage(), ex);
            doc.setProcessingStatus(DocumentProcessingStatus.FAILED);
            documentRepository.save(doc);

            job.setStatus(DocumentProcessingStatus.FAILED);
            job.setErrorMessage(ex.getMessage());
            job.setCompletedAt(OffsetDateTime.now());
            job.setDurationMs(System.currentTimeMillis() - startMs);
            logs.add("FAILED: " + ex.getMessage());
            job.setProcessingLogsJson(logs);
            jobRepository.save(job);
        }
    }

    private void updateStatus(ProjectDocument doc, DocumentProcessingJob job, DocumentProcessingStatus status, List<String> logs, String msg) {
        doc.setProcessingStatus(status);
        documentRepository.save(doc);
        job.setStatus(status);
        logs.add("[" + status.name() + "] " + msg);
        job.setProcessingLogsJson(logs);
        jobRepository.save(job);
    }

    private void persistProjectInformation(ProjectDocument doc, DocumentExtraction extraction, JsonNode qwen) {
        JsonNode p = qwen.path("project");
        ExtractedProjectInformation info = projectInfoRepository.findByDocumentId(doc.getId())
                .orElse(ExtractedProjectInformation.builder()
                        .documentId(doc.getId())
                        .extractionId(extraction.getId())
                        .build());
        info.setExtractionId(extraction.getId());
        info.setProjectName(textOrNull(p, "name"));
        info.setProjectRefNumber(textOrNull(p, "ref_number"));
        info.setProjectType(textOrNull(p, "type"));
        info.setDescription(textOrNull(p, "description"));
        info.setDeveloper(textOrNull(p, "developer"));
        info.setTenderHolder(textOrNull(p, "tender_holder"));
        info.setContractor(textOrNull(p, "contractor"));
        info.setExecutingAgency(textOrNull(p, "executing_agency"));
        info.setRegulatoryAuthority(textOrNull(p, "regulatory_authority"));
        info.setEcNumber(textOrNull(p, "ec_number"));
        info.setClearanceCategory(textOrNull(p, "clearance_category"));
        info.setCountry(textOrNull(p, "country"));
        info.setState(textOrNull(p, "state"));
        info.setDistrict(textOrNull(p, "district"));
        info.setSubdistrict(textOrNull(p, "subdistrict"));
        info.setVillage(textOrNull(p, "village"));
        info.setBlock(textOrNull(p, "block"));
        info.setSurveyNumber(textOrNull(p, "survey_number"));
        info.setPlotNumber(textOrNull(p, "plot_number"));
        info.setForestCompartment(textOrNull(p, "forest_compartment"));
        info.setLocationDescription(textOrNull(p, "location_description"));
        info.setProjectArea(p.hasNonNull("project_area") ? p.get("project_area").asDouble() : null);
        info.setProjectAreaUnit(textOrNull(p, "project_area_unit"));
        info.setCommencementDate(textOrNull(p, "commencement_date"));
        info.setCompletionDate(textOrNull(p, "completion_date"));
        info.setApprovalDate(textOrNull(p, "approval_date"));
        info.setVegetationJson(objectMapper.convertValue(qwen.path("vegetation"), new TypeReference<>() {}));
        info.setDeadlinesJson(extractObjectList(qwen.path("deadlines")));
        info.setRegulatoryReferencesJson(extractObjectList(qwen.path("regulatory_references")));
        info.setReviewStatus("PENDING_REVIEW");
        projectInfoRepository.save(info);
    }

    private void persistExtractedObligations(ProjectDocument doc, DocumentExtraction extraction, JsonNode qwen, double ocrConf) {
        extractedObligationRepository.deleteByDocumentId(doc.getId());
        JsonNode arr = qwen.path("obligations");
        if (!arr.isArray()) return;

        List<ExtractedObligation> list = new ArrayList<>();
        for (JsonNode ob : arr) {
            String desc = textOrNull(ob, "description");
            if (desc == null || desc.isBlank()) continue;

            // Calibrated confidence: combine model hint with OCR quality & traceability
            double modelConf = ob.hasNonNull("confidence") ? ob.get("confidence").asDouble() : 0.6;
            boolean hasTrace = ob.hasNonNull("source_page") && ob.hasNonNull("source_text") && !ob.get("source_text").asText("").isBlank();
            double calibrated = Math.round(((modelConf * 0.4) + (ocrConf * 0.4) + (hasTrace ? 0.2 : 0.0)) * 100.0) / 100.0;

            list.add(ExtractedObligation.builder()
                    .documentId(doc.getId())
                    .extractionId(extraction.getId())
                    .projectId(doc.getProjectId())
                    .organizationId(doc.getOrganizationId())
                    .category(textOrNull(ob, "category") != null ? textOrNull(ob, "category") : "OTHER_REGULATORY_CONDITIONS")
                    .description(desc)
                    .requiredAction(textOrNull(ob, "required_action"))
                    .targetQuantity(ob.hasNonNull("target_quantity") ? ob.get("target_quantity").asDouble() : null)
                    .unit(textOrNull(ob, "unit"))
                    .deadline(textOrNull(ob, "deadline"))
                    .verificationFrequency(textOrNull(ob, "verification_frequency"))
                    .applicableLocation(textOrNull(ob, "applicable_location"))
                    .regulatoryReference(textOrNull(ob, "regulatory_reference"))
                    .sourcePage(ob.hasNonNull("source_page") ? ob.get("source_page").asInt() : 1)
                    .sourceText(textOrNull(ob, "source_text"))
                    .confidence(calibrated)
                    .reviewStatus("PENDING_REVIEW")
                    .build());
        }
        extractedObligationRepository.saveAll(list);
    }

    private String textOrNull(JsonNode node, String field) {
        if (node == null || !node.hasNonNull(field)) return null;
        String val = node.get(field).asText();
        return val.isBlank() ? null : val;
    }

    private List<String> extractStringList(JsonNode node) {
        if (node == null || !node.isArray()) return List.of();
        List<String> out = new ArrayList<>();
        node.forEach(n -> out.add(n.asText()));
        return out;
    }

    private List<Map<String, Object>> extractObjectList(JsonNode node) {
        if (node == null || !node.isArray()) return List.of();
        return objectMapper.convertValue(node, new TypeReference<>() {});
    }
}
