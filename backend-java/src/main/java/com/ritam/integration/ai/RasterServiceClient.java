package com.ritam.integration.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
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
public class RasterServiceClient {

    private final RestTemplate restTemplate;
    private final RitamProperties properties;
    private final ObjectMapper objectMapper;

    @SuppressWarnings("unchecked")
    public Map<String, Object> processChangeDetection(
            byte[] baselineGeoTiff,
            byte[] currentGeoTiff,
            double declineThreshold,
            double gainThreshold,
            Map<String, Object> boundaryGeoJson
    ) {
        String url = properties.getAi().getRasterServiceUrl() + "/process/change-detection";
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("baseline_file", new NamedByteArrayResource(baselineGeoTiff, "baseline.tif"));
        body.add("current_file", new NamedByteArrayResource(currentGeoTiff, "current.tif"));
        body.add("decline_threshold", String.valueOf(declineThreshold));
        body.add("gain_threshold", String.valueOf(gainThreshold));
        if (boundaryGeoJson != null) {
            try {
                body.add("boundary_geojson", objectMapper.writeValueAsString(boundaryGeoJson));
            } catch (Exception e) {
                throw new IllegalStateException("Failed to serialize boundary GeoJSON", e);
            }
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        HttpEntity<MultiValueMap<String, Object>> request = new HttpEntity<>(body, headers);

        ResponseEntity<Map> response = restTemplate.exchange(url, HttpMethod.POST, request, Map.class);
        if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
            throw new IllegalStateException("Raster service returned status " + response.getStatusCode());
        }
        return (Map<String, Object>) response.getBody();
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
