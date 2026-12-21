package com.ritam.digitaltwin.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "lifecycle_events")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class LifecycleEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "tender_id")
    private String tenderId;

    @Column(name = "lifecycle_track", nullable = false)
    private String lifecycleTrack;

    @Column(name = "lifecycle_type", nullable = false)
    private String lifecycleType;

    @Column(name = "event_type", nullable = false)
    private String eventType;

    @Column(name = "event_title", nullable = false)
    private String eventTitle;

    @Column(name = "event_description", columnDefinition = "TEXT")
    private String eventDescription;

    @Column(name = "source_phase", nullable = false)
    private String sourcePhase;

    @Column(name = "source_entity_type")
    private String sourceEntityType;

    @Column(name = "source_entity_id")
    private String sourceEntityId;

    @Column(name = "source_version")
    private String sourceVersion;

    @Column(name = "occurred_at")
    private OffsetDateTime occurredAt;

    @Column(name = "recorded_at", nullable = false)
    @Builder.Default
    private OffsetDateTime recordedAt = OffsetDateTime.now();

    @Column(name = "approved_at")
    private OffsetDateTime approvedAt;

    @Column(nullable = false)
    @Builder.Default
    private String status = "PENDING";

    @Column(name = "department_id")
    private UUID departmentId;

    @Column(name = "responsible_user_id")
    private UUID responsibleUserId;

    @Column(name = "evidence_reference")
    private String evidenceReference;

    @Column(name = "depends_on_event_id")
    private UUID dependsOnEventId;

    @Column(name = "superseded_by_event_id")
    private UUID supersededByEventId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "metadata_json", columnDefinition = "jsonb")
    private Map<String, Object> metadataJson;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;
}
