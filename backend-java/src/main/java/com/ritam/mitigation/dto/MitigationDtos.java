package com.ritam.mitigation.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.ritam.mitigation.entity.ActionStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.OffsetDateTime;
import java.util.UUID;

public final class MitigationDtos {

    public record ActionCreateRequest(
            @NotNull @JsonProperty("project_id") UUID projectId,
            @JsonProperty("obligation_id") UUID obligationId,
            @JsonProperty("change_event_id") UUID changeEventId,
            @JsonProperty("responsible_officer_id") UUID responsibleOfficerId,
            @NotBlank @JsonProperty("action_type") String actionType,
            @NotNull @JsonProperty("target_quantity") Integer targetQuantity,
            JsonNode location,
            OffsetDateTime deadline
    ) {}

    public record ActionUpdateRequest(
            @JsonProperty("completed_quantity") Integer completedQuantity,
            @JsonProperty("verified_quantity") Integer verifiedQuantity,
            @JsonProperty("surviving_quantity") Integer survivingQuantity,
            @JsonProperty("responsible_officer_id") UUID responsibleOfficerId,
            ActionStatus status,
            OffsetDateTime deadline
    ) {}

    public record ActionResponse(
            UUID id,
            @JsonProperty("project_id") UUID projectId,
            @JsonProperty("obligation_id") UUID obligationId,
            @JsonProperty("change_event_id") UUID changeEventId,
            @JsonProperty("responsible_officer_id") UUID responsibleOfficerId,
            @JsonProperty("action_type") String actionType,
            @JsonProperty("target_quantity") Integer targetQuantity,
            @JsonProperty("completed_quantity") Integer completedQuantity,
            @JsonProperty("verified_quantity") Integer verifiedQuantity,
            @JsonProperty("surviving_quantity") Integer survivingQuantity,
            JsonNode location,
            ActionStatus status,
            OffsetDateTime deadline,
            @JsonProperty("created_at") OffsetDateTime createdAt,
            @JsonProperty("updated_at") OffsetDateTime updatedAt
    ) {}
}
