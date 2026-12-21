package com.ritam.integration.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.ritam.common.exception.BadRequestException;
import com.ritam.config.RitamProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.util.*;

@Slf4j
@Component
@RequiredArgsConstructor
public class HttpPaddleOcrClient implements PaddleOcrClient {

    private final RestClient copernicusRestClient;
    private final RitamProperties properties;

    @Override
    public OcrResult extractPageImage(byte[] pngBytes, String documentId, int pageNumber, String language) {
        HttpHeaders fileHeaders = new HttpHeaders();
        fileHeaders.setContentType(MediaType.IMAGE_PNG);
        ByteArrayResource resource = new ByteArrayResource(pngBytes) {
            @Override
            public String getFilename() {
                return "page-" + pageNumber + ".png";
            }
        };

        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", new HttpEntity<>(resource, fileHeaders));
        body.add("documentId", documentId + "-p" + pageNumber);
        body.add("sourceType", "ENVIRONMENTAL_DOCUMENT");
        if (language != null && !language.isBlank()) {
            body.add("language", language);
        }
        body.add("preprocessingEnabled", "true");

        try {
            JsonNode root = copernicusRestClient.post()
                    .uri(properties.getAi().getPaddleOcrUrl() + "/extract")
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);

            if (root == null) {
                throw new BadRequestException("PaddleOCR returned empty response for page " + pageNumber);
            }

            String rawText = root.hasNonNull("fullText") ? root.get("fullText").asText("") : root.path("rawText").asText("");
            double overallConf = root.path("overallConfidence").asDouble(0.0);
            boolean requiresReview = root.path("requiresReview").asBoolean(false);

            List<Map<String, Object>> lines = new ArrayList<>();
            JsonNode regionsNode = root.has("extractedText") && root.get("extractedText").isArray()
                    ? root.get("extractedText")
                    : root.get("lines");
            if (regionsNode != null && regionsNode.isArray()) {
                for (JsonNode line : regionsNode) {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("text", line.path("text").asText(""));
                    item.put("confidence", line.path("confidence").asDouble(0.0));
                    item.put("bbox", line.has("boundingBox") ? line.get("boundingBox") : line.get("bbox"));
                    lines.add(item);
                }
            }
            return new OcrResult(rawText, overallConf, lines, requiresReview);
        } catch (Exception ex) {
            log.error("PaddleOCR request failed on doc={} page={}: {}", documentId, pageNumber, ex.getMessage());
            throw new BadRequestException("PaddleOCR extraction failed: " + ex.getMessage());
        }
    }
}
