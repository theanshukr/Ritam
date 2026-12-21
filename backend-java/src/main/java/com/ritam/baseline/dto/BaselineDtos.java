package com.ritam.baseline.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

public final class BaselineDtos {

    public record BaselineCreateRequest(
            @NotNull @JsonProperty("project_id") UUID projectId,
            @JsonProperty("estimated_trees") Integer estimatedTrees,
            @JsonProperty("green_cover_percentage") Double greenCoverPercentage,
            @JsonProperty("vegetation_condition") String vegetationCondition,
            @JsonProperty("sensitive_zones_count") Integer sensitiveZonesCount,
            @JsonProperty("spatial_data") JsonNode spatialData,
            @JsonProperty("observation_date") LocalDate observationDate,
            @JsonProperty("ndvi_mean") Double ndviMean,
            @JsonProperty("ndvi_min") Double ndviMin,
            @JsonProperty("ndvi_max") Double ndviMax,
            @JsonProperty("source_imagery_ref") String sourceImageryRef,
            @JsonProperty("metadata_json") Map<String, Object> metadataJson
    ) {}

    public record BaselineUpdateRequest(
            @JsonProperty("estimated_trees") Integer estimatedTrees,
            @JsonProperty("green_cover_percentage") Double greenCoverPercentage,
            @JsonProperty("vegetation_condition") String vegetationCondition,
            @JsonProperty("sensitive_zones_count") Integer sensitiveZonesCount,
            @JsonProperty("spatial_data") JsonNode spatialData,
            @JsonProperty("observation_date") LocalDate observationDate,
            @JsonProperty("ndvi_mean") Double ndviMean,
            @JsonProperty("ndvi_min") Double ndviMin,
            @JsonProperty("ndvi_max") Double ndviMax,
            @JsonProperty("source_imagery_ref") String sourceImageryRef,
            @JsonProperty("metadata_json") Map<String, Object> metadataJson
    ) {}

    public record BaselineResponse(
            UUID id,
            @JsonProperty("project_id") UUID projectId,
            @JsonProperty("estimated_trees") Integer estimatedTrees,
            @JsonProperty("green_cover_percentage") Double greenCoverPercentage,
            @JsonProperty("vegetation_condition") String vegetationCondition,
            @JsonProperty("sensitive_zones_count") Integer sensitiveZonesCount,
            @JsonProperty("spatial_data") JsonNode spatialData,
            @JsonProperty("observation_date") LocalDate observationDate,
            @JsonProperty("ndvi_mean") Double ndviMean,
            @JsonProperty("ndvi_min") Double ndviMin,
            @JsonProperty("ndvi_max") Double ndviMax,
            @JsonProperty("source_imagery_ref") String sourceImageryRef,
            @JsonProperty("metadata_json") Map<String, Object> metadataJson,
            @JsonProperty("responsible_user_id") UUID responsibleUserId,
            @JsonProperty("created_at") OffsetDateTime createdAt,
            @JsonProperty("updated_at") OffsetDateTime updatedAt
    ) {}
}
