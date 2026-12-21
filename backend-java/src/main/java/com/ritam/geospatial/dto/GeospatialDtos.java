package com.ritam.geospatial.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.ritam.document.entity.CoordinateClassification;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public final class GeospatialDtos {

    public record ManualCoordinateRequest(
            @JsonProperty("raw_coordinate_text") String rawCoordinateText,
            Double latitude,
            Double longitude,
            Double easting,
            Double northing,
            @JsonProperty("utm_zone") Integer utmZone,
            String hemisphere,
            @JsonProperty("source_crs") String sourceCrs,
            String datum,
            CoordinateClassification classification
    ) {}

    public record GeometryValidationResult(
            boolean valid,
            @JsonProperty("validation_status") String validationStatus,
            @JsonProperty("geometry_type") String geometryType,
            @JsonProperty("area_hectares") double areaHectares,
            List<String> errors,
            List<String> warnings,
            @JsonProperty("correction_suggestions") List<String> correctionSuggestions,
            @JsonProperty("suggested_corrected_geometry") JsonNode suggestedCorrectedGeometry
    ) {}

    public record BoundaryUpdateRequest(
            JsonNode geometry,
            @JsonProperty("source_crs") String sourceCrs,
            @JsonProperty("source_type") String sourceType
    ) {}

    public record GenerateBoundaryRequest(
            @JsonProperty("coordinate_ids") List<UUID> coordinateIds,
            @JsonProperty("geometry_type") String geometryType
    ) {}

    public record ReviewActionRequest(
            String notes,
            @JsonProperty("rejection_reason") String rejectionReason
    ) {}

    public record GeometryVersionResponse(
            UUID id,
            @JsonProperty("project_geometry_id") UUID projectGeometryId,
            @JsonProperty("version_number") Integer versionNumber,
            @JsonProperty("previous_version_id") UUID previousVersionId,
            JsonNode geometry,
            @JsonProperty("source_crs") String sourceCrs,
            @JsonProperty("area_hectares") Double areaHectares,
            @JsonProperty("source_type") String sourceType,
            @JsonProperty("validation_status") String validationStatus,
            @JsonProperty("validation_warnings") List<String> validationWarnings,
            @JsonProperty("correction_suggestions") List<String> correctionSuggestions,
            @JsonProperty("created_at") OffsetDateTime createdAt
    ) {}
}
