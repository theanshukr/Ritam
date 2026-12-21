package com.ritam.document.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.ritam.document.entity.CoordinateClassification;
import com.ritam.document.entity.DocumentCategory;
import com.ritam.document.entity.DocumentProcessingStatus;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class DocumentDtos {

    public record DocumentUploadResponse(
            @JsonProperty("document_id") UUID documentId,
            @JsonProperty("project_id") UUID projectId,
            @JsonProperty("original_filename") String originalFilename,
            @JsonProperty("document_category") DocumentCategory documentCategory,
            @JsonProperty("processing_status") DocumentProcessingStatus processingStatus,
            @JsonProperty("file_hash_sha256") String fileHashSha256,
            @JsonProperty("uploaded_at") OffsetDateTime uploadedAt
    ) {}

    public record DocumentStatusResponse(
            @JsonProperty("document_id") UUID documentId,
            @JsonProperty("processing_status") DocumentProcessingStatus processingStatus,
            @JsonProperty("page_count") Integer pageCount,
            @JsonProperty("attempt_count") Integer attemptCount,
            @JsonProperty("duration_ms") Long durationMs,
            @JsonProperty("error_message") String errorMessage,
            @JsonProperty("processing_logs") List<String> processingLogs
    ) {}

    public record ExtractedProjectUpdateRequest(
            @JsonProperty("project_name") String projectName,
            @JsonProperty("project_ref_number") String projectRefNumber,
            @JsonProperty("project_type") String projectType,
            String description,
            String developer,
            @JsonProperty("tender_holder") String tenderHolder,
            String contractor,
            @JsonProperty("executing_agency") String executingAgency,
            @JsonProperty("regulatory_authority") String regulatoryAuthority,
            @JsonProperty("ec_number") String ecNumber,
            @JsonProperty("clearance_category") String clearanceCategory,
            String state,
            String district,
            String village,
            @JsonProperty("project_area") Double projectArea,
            @JsonProperty("project_area_unit") String projectAreaUnit,
            @JsonProperty("commencement_date") String commencementDate,
            @JsonProperty("completion_date") String completionDate
    ) {}

    public record CoordinateUpdateRequest(
            Double latitude,
            Double longitude,
            @JsonProperty("source_crs") String sourceCrs,
            CoordinateClassification classification
    ) {}

    public record ReviewDecisionPayload(
            String decision,
            String notes,
            @JsonProperty("geojson_boundary") JsonNode geojsonBoundary
    ) {}

    public record ExtractionBundleResponse(
            UUID documentId,
            UUID projectId,
            String originalFilename,
            DocumentProcessingStatus processingStatus,
            Map<String, Object> extraction,
            Map<String, Object> projectInformation,
            Map<String, Object> geometryReview,
            List<Map<String, Object>> approvalHistory
    ) {}
}
