package com.ritam.tree.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.ritam.tree.entity.TreeStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public final class TreeDtos {

    public record TreeCreateRequest(
            @NotBlank @JsonProperty("tree_tag") String treeTag,
            @NotNull @JsonProperty("project_id") UUID projectId,
            @NotNull @JsonProperty("mitigation_action_id") UUID mitigationActionId,
            @NotBlank String species,
            @NotNull Double lat,
            @NotNull Double lng,
            @JsonProperty("plantation_date") LocalDate plantationDate,
            @JsonProperty("health_observations") String healthObservations
    ) {}

    public record TreeUpdateRequest(
            String species,
            TreeStatus status,
            @JsonProperty("health_observations") String healthObservations,
            @JsonProperty("survival_status") String survivalStatus,
            @JsonProperty("verification_status") String verificationStatus
    ) {}

    public record TreeResponse(
            UUID id,
            @JsonProperty("tree_tag") String treeTag,
            @JsonProperty("project_id") UUID projectId,
            @JsonProperty("mitigation_action_id") UUID mitigationActionId,
            String species,
            TreeStatus status,
            JsonNode location,
            @JsonProperty("plantation_date") LocalDate plantationDate,
            @JsonProperty("photo_url") String photoUrl,
            @JsonProperty("verification_status") String verificationStatus,
            @JsonProperty("health_observations") String healthObservations,
            @JsonProperty("survival_status") String survivalStatus,
            @JsonProperty("last_verified") OffsetDateTime lastVerified,
            @JsonProperty("created_at") OffsetDateTime createdAt
    ) {}

    public record TreeVerificationHistoryResponse(
            UUID id,
            @JsonProperty("tree_id") UUID treeId,
            @JsonProperty("verified_by") UUID verifiedBy,
            @JsonProperty("verification_status") String verificationStatus,
            @JsonProperty("survival_status") String survivalStatus,
            @JsonProperty("health_observations") String healthObservations,
            @JsonProperty("evidence_record_id") UUID evidenceRecordId,
            @JsonProperty("verified_at") OffsetDateTime verifiedAt
    ) {}
}
