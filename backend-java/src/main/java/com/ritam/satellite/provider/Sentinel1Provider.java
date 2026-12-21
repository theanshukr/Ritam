package com.ritam.satellite.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.ritam.common.exception.BadRequestException;
import com.ritam.config.RitamProperties;
import com.ritam.satellite.entity.SatelliteMission;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class Sentinel1Provider implements SatelliteDataProvider {

    private final RestClient copernicusRestClient;
    private final RitamProperties properties;

    @Override
    public SatelliteMission mission() {
        return SatelliteMission.SENTINEL_1;
    }

    @Override
    public String providerName() {
        return "Copernicus CDSE Sentinel-1 SAR GRD";
    }

    @Override
    public List<DiscoveredScene> search(double[] bbox, LocalDate startDate, LocalDate endDate, double maxCloudCover) {
        String token = fetchToken();
        Map<String, Object> body = Map.of(
                "bbox", bbox,
                "datetime", startDate + "T00:00:00Z/" + endDate + "T23:59:59Z",
                "collections", List.of("sentinel-1-grd"),
                "limit", 25
        );
        JsonNode root = copernicusRestClient.post()
                .uri(properties.getCopernicus().getBaseUrl() + "/api/v1/catalog/1.0.0/search")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);

        List<DiscoveredScene> list = new ArrayList<>();
        if (root != null && root.has("features")) {
            for (JsonNode f : root.get("features")) {
                list.add(new DiscoveredScene(
                        f.path("id").asText("s1-unknown"),
                        SatelliteMission.SENTINEL_1,
                        f.path("properties").path("datetime").asText(""),
                        "GRD",
                        null, // SAR is cloud-penetrating
                        "VV/VH",
                        10.0,
                        List.of("VV", "VH"),
                        "https://sh.dataspace.copernicus.eu/api/v1/process/1.0.0"
                ));
            }
        }
        return list;
    }

    @Override
    public AcquiredProduct acquireAndProcess(String sceneId, double[] bbox, LocalDate obsDate, double maxCloudCover) {
        String token = fetchToken();
        String sarEvalscript = """
                //VERSION=3
                function setup() {
                  return { input: ["VV", "VH", "dataMask"], output: { bands: 4 } };
                }
                function evaluatePixel(s) {
                  if (s.dataMask === 0) return [0, 0, 0, 0];
                  return [s.VV * 2.0, s.VH * 4.0, s.VV / (s.VH + 0.01) * 0.25, 1];
                }
                """;
        Map<String, Object> body = Map.of(
                "input", Map.of(
                        "bounds", Map.of("bbox", bbox),
                        "data", List.of(Map.of(
                                "type", "sentinel-1-grd",
                                "dataFilter", Map.of("timeRange", Map.of(
                                        "from", obsDate.minusDays(2) + "T00:00:00Z",
                                        "to", obsDate.plusDays(2) + "T23:59:59Z"
                                ))
                        ))
                ),
                "output", Map.of(
                        "width", 512,
                        "height", 512,
                        "responses", List.of(Map.of("identifier", "default", "format", Map.of("type", "image/png")))
                ),
                "evalscript", sarEvalscript
        );

        byte[] bytes = copernicusRestClient.post()
                .uri(properties.getCopernicus().getBaseUrl() + "/api/v1/process/1.0.0")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.IMAGE_PNG)
                .body(body)
                .retrieve()
                .body(byte[].class);

        if (bytes == null || bytes.length == 0) {
            throw new BadRequestException("Copernicus Sentinel-1 SAR returned empty payload");
        }

        return new AcquiredProduct(
                "SAR_BACKSCATTER",
                bytes,
                "image/png",
                10.0,
                Map.of("polarization", "VV/VH", "scene_id", sceneId),
                Map.of("mission", "SENTINEL_1", "processing_level", "GRD", "resolution_m", 10.0)
        );
    }

    private String fetchToken() {
        String id = properties.getCopernicus().getClientId();
        String secret = properties.getCopernicus().getClientSecret();
        if (id == null || id.isBlank() || secret == null || secret.isBlank()) {
            throw new BadRequestException("Copernicus CDSE credentials (SENTINEL_CLIENT_ID / SENTINEL_CLIENT_SECRET) are not configured");
        }
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", id);
        form.add("client_secret", secret);

        JsonNode res = copernicusRestClient.post()
                .uri(properties.getCopernicus().getTokenUrl())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(JsonNode.class);
        if (res == null || !res.has("access_token")) {
            throw new BadRequestException("Failed to authenticate with Copernicus CDSE for Sentinel-1");
        }
        return res.get("access_token").asText();
    }
}
