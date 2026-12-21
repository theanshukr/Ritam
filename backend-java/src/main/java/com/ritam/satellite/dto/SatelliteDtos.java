package com.ritam.satellite.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.ritam.integration.copernicus.CopernicusClient.SceneSummary;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class SatelliteDtos {

    public record SceneSearchResponse(
            @JsonProperty("project_id") UUID projectId,
            int count,
            List<SceneSummary> scenes
    ) {}

    public record NdviResponse(
            @JsonProperty("project_id") UUID projectId,
            @JsonProperty("scene_id") UUID sceneId,
            @JsonProperty("ndvi_mean") double ndviMean,
            @JsonProperty("ndvi_min") double ndviMin,
            @JsonProperty("ndvi_max") double ndviMax,
            @JsonProperty("sample_count") int sampleCount
    ) {}

    public record CompareResponse(
            @JsonProperty("project_id") UUID projectId,
            @JsonProperty("baseline_ndvi_mean") double baselineNdviMean,
            @JsonProperty("current_ndvi_mean") double currentNdviMean,
            @JsonProperty("ndvi_delta") double ndviDelta,
            String classification,
            String severity,
            @JsonProperty("change_event_id") UUID changeEventId,
            @JsonProperty("evidence_record_id") UUID evidenceRecordId
    ) {}

    public record SatelliteHistoryItem(
            UUID id,
            @JsonProperty("project_id") UUID projectId,
            @JsonProperty("scene_id") String sceneId,
            @JsonProperty("acquisition_date") OffsetDateTime acquisitionDate,
            @JsonProperty("cloud_cover_pct") Double cloudCoverPct,
            String source,
            String provider,
            @JsonProperty("ndvi_mean") Double ndviMean,
            @JsonProperty("ndvi_min") Double ndviMin,
            @JsonProperty("ndvi_max") Double ndviMax,
            @JsonProperty("metadata_json") Map<String, Object> metadataJson,
            @JsonProperty("created_at") OffsetDateTime createdAt
    ) {}
}
