package com.ritam.obligation.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.ritam.obligation.entity.ObligationCategory;
import com.ritam.obligation.entity.ObligationStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ObligationDtos {

    public record ObligationCreateRequest(
            @NotNull @JsonProperty("project_id") UUID projectId,
            @NotNull ObligationCategory category,
            @NotBlank String description,
            @NotNull @JsonProperty("required_target") Double requiredTarget,
            @JsonProperty("target_unit") String targetUnit,
            @JsonProperty("applicable_area") JsonNode applicableArea,
            OffsetDateTime deadline,
            @JsonProperty("verification_frequency_days") Integer verificationFrequencyDays,
            @JsonProperty("compliance_criteria") Map<String, Object> complianceCriteria,
            @JsonProperty("supporting_documents") List<String> supportingDocuments
    ) {}

    public record ObligationUpdateRequest(
            ObligationCategory category,
            String description,
            @JsonProperty("required_target") Double requiredTarget,
            @JsonProperty("target_unit") String targetUnit,
            @JsonProperty("applicable_area") JsonNode applicableArea,
            OffsetDateTime deadline,
            @JsonProperty("verification_frequency_days") Integer verificationFrequencyDays,
            @JsonProperty("compliance_criteria") Map<String, Object> complianceCriteria,
            @JsonProperty("supporting_documents") List<String> supportingDocuments
    ) {}

    public record ObligationStatusUpdateRequest(
            @NotNull ObligationStatus status
    ) {}

    public record ObligationResponse(
            UUID id,
            @JsonProperty("project_id") UUID projectId,
            @JsonProperty("organization_id") UUID organizationId,
            ObligationCategory category,
            String description,
            @JsonProperty("required_target") Double requiredTarget,
            @JsonProperty("target_unit") String targetUnit,
            @JsonProperty("applicable_area") JsonNode applicableArea,
            OffsetDateTime deadline,
            @JsonProperty("verification_frequency_days") Integer verificationFrequencyDays,
            @JsonProperty("compliance_criteria") Map<String, Object> complianceCriteria,
            ObligationStatus status,
            @JsonProperty("supporting_documents") List<String> supportingDocuments,
            @JsonProperty("created_at") OffsetDateTime createdAt,
            @JsonProperty("updated_at") OffsetDateTime updatedAt
    ) {}
}
