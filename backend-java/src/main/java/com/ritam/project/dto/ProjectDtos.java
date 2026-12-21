package com.ritam.project.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.ritam.project.entity.ProjectStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.OffsetDateTime;
import java.util.UUID;

public final class ProjectDtos {

    public record ProjectCreateRequest(
            @NotBlank String name,
            String description,
            @NotNull @JsonProperty("geojson_boundary") JsonNode geojsonBoundary
    ) {}

    public record ProjectUpdateRequest(
            String name,
            String description,
            ProjectStatus status,
            @JsonProperty("geojson_boundary") JsonNode geojsonBoundary
    ) {}

    public record ProjectResponse(
            UUID id,
            String name,
            String description,
            ProjectStatus status,
            @JsonProperty("organization_id") UUID organizationId,
            @JsonProperty("area_hectares") Double areaHectares,
            JsonNode boundary,
            @JsonProperty("created_at") OffsetDateTime createdAt,
            @JsonProperty("updated_at") OffsetDateTime updatedAt
    ) {}
}
