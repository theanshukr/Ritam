package com.ritam.integration.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ritam.config.RitamProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class QwenIntelligenceClient {

    private final RestTemplate restTemplate;
    private final RitamProperties properties;
    private final ObjectMapper objectMapper;

    @SuppressWarnings("unchecked")
    public Map<String, Object> interpretChange(Map<String, Object> payload) {
        return callQwenEndpoint("/interpret-change", payload);
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> interpretRisk(Map<String, Object> payload) {
        return callQwenEndpoint("/interpret-risk", payload);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> callQwenEndpoint(String path, Map<String, Object> payload) {
        String url = properties.getAi().getQwenUrl() + path;
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        try {
            String json = objectMapper.writeValueAsString(payload);
            HttpEntity<String> entity = new HttpEntity<>(json, headers);
            ResponseEntity<Map> resp = restTemplate.exchange(url, HttpMethod.POST, entity, Map.class);
            if (resp.getStatusCode().is2xxSuccessful() && resp.getBody() != null) {
                return (Map<String, Object>) resp.getBody();
            }
            throw new IllegalStateException("Qwen service returned HTTP " + resp.getStatusCode());
        } catch (Exception ex) {
            log.warn("Qwen endpoint {} unavailable or returned invalid response: {}", path, ex.getMessage());
            throw new IllegalStateException("Qwen inference unavailable: " + ex.getMessage(), ex);
        }
    }
}
