package com.ritam.evidence.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.ritam.evidence.entity.EvidenceVerificationStatus;
import jakarta.validation.constraints.NotNull;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

public final class EvidenceDtos {

    public record EvidenceVerifyRequest(
            @NotNull EvidenceVerificationStatus status,
            String notes
    ) {}

    public record EvidenceResponse(
            UUID id,
            @JsonProperty("project_id") UUID projectId,
            @JsonProperty("obligation_id") UUID obligationId,
            @JsonProperty("organization_id") UUID organizationId,
            @JsonProperty("entity_id") String entityId,
            @JsonProperty("entity_type") String entityType,
            @JsonProperty("evidence_type") String evidenceType,
            String url,
            @JsonProperty("object_key") String objectKey,
            @JsonProperty("file_name") String fileName,
            @JsonProperty("content_type") String contentType,
            @JsonProperty("file_size_bytes") Long fileSizeBytes,
            String classification,
            @JsonProperty("file_hash_sha256") String fileHashSha256,
            JsonNode location,
            @JsonProperty("uploaded_by") UUID uploadedBy,
            @JsonProperty("verification_status") EvidenceVerificationStatus verificationStatus,
            @JsonProperty("verified_by") UUID verifiedBy,
            @JsonProperty("verified_at") OffsetDateTime verifiedAt,
            @JsonProperty("verification_notes") String verificationNotes,
            @JsonProperty("metadata_json") Map<String, Object> metadataJson,
            @JsonProperty("created_at") OffsetDateTime createdAt
    ) {}
}
