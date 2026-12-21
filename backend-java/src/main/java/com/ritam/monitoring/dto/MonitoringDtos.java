package com.ritam.monitoring.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

public final class MonitoringDtos {

    public record ReviewDecisionRequest(
            @NotBlank String status,
            @JsonProperty("target_trees") Integer targetTrees,
            @JsonProperty("obligation_id") UUID obligationId
    ) {}

    public record ChangeEventResponse(
            UUID id,
            @JsonProperty("project_id") UUID projectId,
            String indicator,
            @JsonProperty("change_type") String changeType,
            String severity,
            Double confidence,
            String status,
            JsonNode location,
            @JsonProperty("ndvi_delta") Double ndviDelta,
            @JsonProperty("baseline_date_from") LocalDate baselineDateFrom,
            @JsonProperty("baseline_date_to") LocalDate baselineDateTo,
            @JsonProperty("current_date_from") LocalDate currentDateFrom,
            @JsonProperty("current_date_to") LocalDate currentDateTo,
            @JsonProperty("evidence_data") Map<String, Object> evidenceData,
            @JsonProperty("reviewed_by") UUID reviewedBy,
            @JsonProperty("reviewed_at") OffsetDateTime reviewedAt,
            @JsonProperty("created_at") OffsetDateTime createdAt
    ) {}

    public record ReviewResultResponse(
            String message,
            String status,
            @JsonProperty("mitigation_action_id") UUID mitigationActionId
    ) {}
}
