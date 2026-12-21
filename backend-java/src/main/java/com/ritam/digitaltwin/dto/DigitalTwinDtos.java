package com.ritam.digitaltwin.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class DigitalTwinDtos {

    public record RegisterLifecycleEventRequest(
            String tenderId,
            String lifecycleTrack,
            String lifecycleType,
            String eventType,
            String eventTitle,
            String eventDescription,
            OffsetDateTime occurredAt,
            String status,
            String evidenceReference
    ) {}

    public record LifecycleNodeDto(
            String nodeId,
            String track,
            String lifecycleType,
            String eventType,
            String title,
            String description,
            String sourcePhase,
            String sourceEntityType,
            String sourceEntityId,
            OffsetDateTime occurredAt,
            OffsetDateTime recordedAt,
            OffsetDateTime approvedAt,
            String status,
            String responsibleRole,
            String evidenceReference,
            String dependsOnNodeId,
            Map<String, Object> metadata
    ) {}

    public record LifecycleGraphResponse(
            UUID projectId,
            String currentPositionLabel,
            String nextPendingMilestone,
            List<LifecycleNodeDto> tenderTrack,
            List<LifecycleNodeDto> environmentalTrack
    ) {}
}
