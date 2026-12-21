package com.ritam.integration.copernicus;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ritam.common.exception.BadRequestException;
import com.ritam.config.RitamProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

@Slf4j
@Component
@RequiredArgsConstructor
public class HttpCopernicusClient implements CopernicusClient {

    private static final String NDVI_STATS_EVALSCRIPT = """
            //VERSION=3
            function setup() {
              return {
                input: [{ bands: ["B04", "B08", "dataMask"] }],
                output: [
                  { id: "ndvi", bands: 1, sampleType: "FLOAT32" },
                  { id: "dataMask", bands: 1 }
                ]
              };
            }
            function evaluatePixel(s) {
              let denom = s.B08 + s.B04;
              let ndvi = denom === 0 ? 0 : (s.B08 - s.B04) / denom;
              return { ndvi: [ndvi], dataMask: [s.dataMask] };
            }
            """;

    private static final String NDVI_COLOR_EVALSCRIPT = """
            //VERSION=3
            function setup() {
              return {
                input: [{ bands: ["B04", "B08", "dataMask"] }],
                output: { bands: 4 }
              };
            }
            function evaluatePixel(s) {
              if (s.dataMask === 0) return [0, 0, 0, 0];
              let denom = s.B08 + s.B04;
              let ndvi = denom === 0 ? 0 : (s.B08 - s.B04) / denom;
              if (ndvi < 0.0) return [0.05, 0.25, 0.65, 0.85];
              if (ndvi < 0.2) return [0.65, 0.45, 0.25, 0.85];
              if (ndvi < 0.4) return [0.95, 0.85, 0.25, 0.85];
              if (ndvi < 0.6) return [0.55, 0.82, 0.25, 0.85];
              return [0.08, 0.48, 0.18, 0.85];
            }
            """;

    private static final String TRUE_COLOR_EVALSCRIPT = """
            //VERSION=3
            function setup() {
              return {
                input: [{ bands: ["B04", "B03", "B02", "dataMask"] }],
                output: { bands: 4 }
              };
            }
            function evaluatePixel(s) {
              if (s.dataMask === 0) return [0, 0, 0, 0];
              return [s.B04 * 2.5, s.B03 * 2.5, s.B02 * 2.5, 1];
            }
            """;

    private final RestClient copernicusRestClient;
    private final RitamProperties properties;
    private final ObjectMapper objectMapper = new ObjectMapper();

    private volatile String cachedToken;
    private volatile Instant tokenExpiry = Instant.EPOCH;

    @Override
    public List<SceneSummary> searchScenes(double[] bbox, LocalDate startDate, LocalDate endDate, double maxCloudCover) {
        String token = getAccessToken();
        Map<String, Object> body = Map.of(
                "bbox", bbox,
                "datetime", startDate + "T00:00:00Z/" + endDate + "T23:59:59Z",
                "collections", List.of("sentinel-2-l2a"),
                "limit", 25,
                "filter", "eo:cloud_cover <= " + maxCloudCover
        );

        JsonNode root = executeWithRetry(() -> copernicusRestClient.post()
                .uri(properties.getCopernicus().getBaseUrl() + "/api/v1/catalog/1.0.0/search")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class));

        List<SceneSummary> scenes = new ArrayList<>();
        if (root != null && root.has("features")) {
            for (JsonNode f : root.get("features")) {
                String id = f.path("id").asText("unknown");
                String dt = f.path("properties").path("datetime").asText("");
                double cc = f.path("properties").path("eo:cloud_cover").asDouble(0.0);
                scenes.add(new SceneSummary(id, dt, cc, "sentinel-2-l2a"));
            }
        }
        return scenes;
    }

    @Override
    public NdviStats computeNdviStats(double[] bbox, LocalDate startDate, LocalDate endDate, double maxCloudCover) {
        String token = getAccessToken();
        Map<String, Object> body = Map.of(
                "input", Map.of(
                        "bounds", Map.of("bbox", bbox),
                        "data", List.of(Map.of(
                                "type", "sentinel-2-l2a",
                                "dataFilter", Map.of("maxCloudCoverage", maxCloudCover)
                        ))
                ),
                "aggregation", Map.of(
                        "timeRange", Map.of(
                                "from", startDate + "T00:00:00Z",
                                "to", endDate + "T23:59:59Z"
                        ),
                        "aggregationInterval", Map.of("of", "P1M"),
                        "evalscript", NDVI_STATS_EVALSCRIPT
                )
        );

        JsonNode root = executeWithRetry(() -> copernicusRestClient.post()
                .uri(properties.getCopernicus().getBaseUrl() + "/api/v1/statistics/1.0.0")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class));

        if (root == null || !root.has("data") || root.get("data").isEmpty()) {
            throw new BadRequestException("No Sentinel-2 NDVI observations found for the requested period");
        }

        double sumMean = 0.0;
        double minVal = Double.POSITIVE_INFINITY;
        double maxVal = Double.NEGATIVE_INFINITY;
        int count = 0;

        for (JsonNode entry : root.get("data")) {
            JsonNode stats = entry.path("outputs").path("ndvi").path("bands").path("B0").path("stats");
            if (!stats.isMissingNode()) {
                sumMean += stats.path("mean").asDouble(0.0);
                minVal = Math.min(minVal, stats.path("min").asDouble(0.0));
                maxVal = Math.max(maxVal, stats.path("max").asDouble(0.0));
                count++;
            }
        }
        if (count == 0) {
            throw new BadRequestException("Sentinel-2 statistical response contained zero valid NDVI intervals");
        }
        return new NdviStats(sumMean / count, minVal, maxVal, count);
    }

    @Override
    public byte[] fetchNdviOverlayPng(double[] bbox, LocalDate startDate, LocalDate endDate, double maxCloudCover, int width, int height) {
        return fetchProcessPng(bbox, startDate, endDate, maxCloudCover, width, height, NDVI_COLOR_EVALSCRIPT);
    }

    @Override
    public byte[] fetchTrueColorPng(double[] bbox, LocalDate startDate, LocalDate endDate, double maxCloudCover, int width, int height) {
        return fetchProcessPng(bbox, startDate, endDate, maxCloudCover, width, height, TRUE_COLOR_EVALSCRIPT);
    }

    private byte[] fetchProcessPng(double[] bbox, LocalDate startDate, LocalDate endDate, double maxCloudCover, int width, int height, String evalscript) {
        String token = getAccessToken();
        Map<String, Object> body = Map.of(
                "input", Map.of(
                        "bounds", Map.of("bbox", bbox),
                        "data", List.of(Map.of(
                                "type", "sentinel-2-l2a",
                                "dataFilter", Map.of(
                                        "timeRange", Map.of(
                                                "from", startDate + "T00:00:00Z",
                                                "to", endDate + "T23:59:59Z"
                                        ),
                                        "maxCloudCoverage", maxCloudCover
                                )
                        ))
                ),
                "output", Map.of(
                        "width", Math.min(Math.max(width, 64), 2048),
                        "height", Math.min(Math.max(height, 64), 2048),
                        "responses", List.of(Map.of(
                                "identifier", "default",
                                "format", Map.of("type", "image/png")
                        ))
                ),
                "evalscript", evalscript
        );

        byte[] bytes = executeWithRetry(() -> copernicusRestClient.post()
                .uri(properties.getCopernicus().getBaseUrl() + "/api/v1/process/1.0.0")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.IMAGE_PNG)
                .body(body)
                .retrieve()
                .body(byte[].class));

        if (bytes == null || bytes.length == 0) {
            throw new BadRequestException("Copernicus Process API returned empty image payload");
        }
        return bytes;
    }

    private synchronized String getAccessToken() {
        if (cachedToken != null && Instant.now().isBefore(tokenExpiry.minusSeconds(30))) {
            return cachedToken;
        }
        String clientId = properties.getCopernicus().getClientId();
        String clientSecret = properties.getCopernicus().getClientSecret();
        if (clientId == null || clientId.isBlank() || clientSecret == null || clientSecret.isBlank()) {
            throw new BadRequestException("Copernicus CDSE credentials (SENTINEL_CLIENT_ID / SENTINEL_CLIENT_SECRET) are not configured");
        }

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);

        JsonNode tokenRes = copernicusRestClient.post()
                .uri(properties.getCopernicus().getTokenUrl())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(JsonNode.class);

        if (tokenRes == null || !tokenRes.has("access_token")) {
            throw new BadRequestException("Failed to obtain Copernicus CDSE access token");
        }
        cachedToken = tokenRes.get("access_token").asText();
        long expiresIn = tokenRes.path("expires_in").asLong(300);
        tokenExpiry = Instant.now().plusSeconds(expiresIn);
        return cachedToken;
    }

    private <T> T executeWithRetry(Supplier<T> call) {
        int maxRetries = Math.max(1, properties.getCopernicus().getMaxRetries());
        long backoffMs = 400L;
        for (int attempt = 1; attempt <= maxRetries; attempt++) {
            try {
                return call.get();
            } catch (RestClientResponseException ex) {
                HttpStatusCode status = ex.getStatusCode();
                boolean retryable = status.value() == 429 || status.is5xxServerError();
                if (!retryable || attempt == maxRetries) {
                    log.error("Copernicus API error ({}): {}", status.value(), ex.getResponseBodyAsString());
                    throw new BadRequestException("Copernicus API request failed with status " + status.value());
                }
                log.warn("Copernicus API transient status {} (attempt {}/{}), retrying in {}ms",
                        status.value(), attempt, maxRetries, backoffMs);
                try {
                    Thread.sleep(backoffMs);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new BadRequestException("Copernicus request interrupted");
                }
                backoffMs *= 2;
            }
        }
        throw new BadRequestException("Copernicus API request failed after retries");
    }
}
