package com.ritam.integration.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ritam.common.exception.BadRequestException;
import com.ritam.config.RitamProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class HttpQwenDocumentClient implements QwenDocumentClient {

    private final RestClient copernicusRestClient;
    private final RitamProperties properties;
    private final ObjectMapper objectMapper;

    @Override
    public JsonNode extractDocument(String documentId, List<Map<String, Object>> pages) {
        Map<String, Object> body = Map.of(
                "document_id", documentId,
                "pages", pages
        );
        try {
            String jsonBody = objectMapper.writeValueAsString(body);
            JsonNode result = copernicusRestClient.post()
                    .uri(properties.getAi().getQwenUrl() + "/extract-document")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(jsonBody)
                    .retrieve()
                    .body(JsonNode.class);
            if (result == null) {
                throw new BadRequestException("Qwen document intelligence returned empty response");
            }
            return result;
        } catch (Exception ex) {
            log.error("Qwen extraction failed for document {}: {}", documentId, ex.getMessage());
            throw new BadRequestException("Qwen document intelligence failed: " + ex.getMessage());
        }
    }
}
