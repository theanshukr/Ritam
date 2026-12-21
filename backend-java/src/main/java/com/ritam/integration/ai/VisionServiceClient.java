package com.ritam.integration.ai;

import com.ritam.config.RitamProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class VisionServiceClient {

    private final RestTemplate restTemplate;
    private final RitamProperties properties;

    @SuppressWarnings("unchecked")
    public Map<String, Object> analyzeEvidence(byte[] imageBytes, String filename, Double confidenceThreshold) {
        String url = properties.getAi().getVisionServiceUrl() + "/analyze-evidence";
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", new NamedByteArrayResource(imageBytes, filename != null ? filename : "evidence.png"));
        if (confidenceThreshold != null) {
            body.add("confidence_threshold", String.valueOf(confidenceThreshold));
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        HttpEntity<MultiValueMap<String, Object>> req = new HttpEntity<>(body, headers);

        ResponseEntity<Map> resp = restTemplate.exchange(url, HttpMethod.POST, req, Map.class);
        if (!resp.getStatusCode().is2xxSuccessful() || resp.getBody() == null) {
            throw new IllegalStateException("Vision service returned HTTP " + resp.getStatusCode());
        }
        return (Map<String, Object>) resp.getBody();
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> validateDetectree2Imagery(byte[] imageBytes, String filename, double maxGsdM) {
        String url = properties.getAi().getVisionServiceUrl() + "/tree-intelligence/validate-imagery";
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", new NamedByteArrayResource(imageBytes, filename != null ? filename : "imagery.tif"));
        body.add("max_gsd_m", String.valueOf(maxGsdM));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        ResponseEntity<Map> resp = restTemplate.exchange(url, HttpMethod.POST, new HttpEntity<>(body, headers), Map.class);
        return resp.getBody() != null ? (Map<String, Object>) resp.getBody() : Map.of();
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> detectDetectree2Crowns(byte[] imageBytes, String filename, double confidenceThreshold) {
        String url = properties.getAi().getVisionServiceUrl() + "/tree-intelligence/detect-crowns";
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", new NamedByteArrayResource(imageBytes, filename != null ? filename : "imagery.tif"));
        body.add("confidence_threshold", String.valueOf(confidenceThreshold));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        ResponseEntity<Map> resp = restTemplate.exchange(url, HttpMethod.POST, new HttpEntity<>(body, headers), Map.class);
        return resp.getBody() != null ? (Map<String, Object>) resp.getBody() : Map.of();
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> coregisterDetectree2Imagery(
            byte[] baselineBytes,
            String baselineFilename,
            byte[] currentBytes,
            String currentFilename,
            String transformModel,
            double maxRmseM
    ) {
        String url = properties.getAi().getVisionServiceUrl() + "/tree-intelligence/coregister";
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("baseline_file", new NamedByteArrayResource(baselineBytes, baselineFilename != null ? baselineFilename : "baseline.tif"));
        body.add("current_file", new NamedByteArrayResource(currentBytes, currentFilename != null ? currentFilename : "current.tif"));
        body.add("transform_model", transformModel != null ? transformModel : "similarity");
        body.add("max_rmse_m", String.valueOf(maxRmseM));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        ResponseEntity<Map> resp = restTemplate.exchange(url, HttpMethod.POST, new HttpEntity<>(body, headers), Map.class);
        return resp.getBody() != null ? (Map<String, Object>) resp.getBody() : Map.of();
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> compareDetectree2Temporal(Map<String, Object> payload) {
        String url = properties.getAi().getVisionServiceUrl() + "/tree-intelligence/compare-temporal";
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<Map> resp = restTemplate.exchange(url, HttpMethod.POST, new HttpEntity<>(payload, headers), Map.class);
        return resp.getBody() != null ? (Map<String, Object>) resp.getBody() : Map.of();
    }

    private static class NamedByteArrayResource extends ByteArrayResource {
        private final String filename;

        NamedByteArrayResource(byte[] byteArray, String filename) {
            super(byteArray);
            this.filename = filename;
        }

        @Override
        public String getFilename() {
            return filename;
        }
    }
}
