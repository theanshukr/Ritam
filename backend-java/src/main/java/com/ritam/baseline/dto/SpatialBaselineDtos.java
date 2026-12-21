package com.ritam.baseline.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.UUID;

public final class SpatialBaselineDtos {

    public record CreateSpatialBaselineRequest(
            @NotNull @JsonProperty("baseline_period_start") LocalDate baselinePeriodStart,
            @NotNull @JsonProperty("baseline_period_end") LocalDate baselinePeriodEnd,
            @JsonProperty("ec_approval_date") LocalDate ecApprovalDate,
            @JsonProperty("project_commencement_date") LocalDate projectCommencementDate,
            @JsonProperty("max_cloud_cover") Double maxCloudCover,
            @JsonProperty("auto_discover") Boolean autoDiscover
    ) {}

    public record BaselineReviewRequest(
            String notes,
            @JsonProperty("rejection_reason") String rejectionReason
    ) {}
}
