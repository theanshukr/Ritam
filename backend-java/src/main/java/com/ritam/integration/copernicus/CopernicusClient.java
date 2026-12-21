package com.ritam.integration.copernicus;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDate;
import java.util.List;

/**
 * Adapter boundary for Copernicus Data Space Ecosystem (CDSE) Sentinel-2 L2A APIs.
 */
public interface CopernicusClient {

    record SceneSummary(
            @JsonProperty("scene_id") String sceneId,
            @JsonProperty("acquisition_date") String acquisitionDate,
            @JsonProperty("cloud_cover_pct") Double cloudCoverPct,
            String collection
    ) {}

    record NdviStats(
            @JsonProperty("ndvi_mean") double ndviMean,
            @JsonProperty("ndvi_min") double ndviMin,
            @JsonProperty("ndvi_max") double ndviMax,
            @JsonProperty("sample_count") int sampleCount
    ) {}

    List<SceneSummary> searchScenes(double[] bbox, LocalDate startDate, LocalDate endDate, double maxCloudCover);

    NdviStats computeNdviStats(double[] bbox, LocalDate startDate, LocalDate endDate, double maxCloudCover);

    byte[] fetchNdviOverlayPng(double[] bbox, LocalDate startDate, LocalDate endDate, double maxCloudCover, int width, int height);

    byte[] fetchTrueColorPng(double[] bbox, LocalDate startDate, LocalDate endDate, double maxCloudCover, int width, int height);
}
