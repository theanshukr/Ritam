package com.ritam.satellite.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "satellite_acquisition_jobs")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class SatelliteAcquisitionJob {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "observation_id", nullable = false)
    private UUID observationId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "scene_id", nullable = false)
    private String sceneId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SatelliteMission mission;

    @Column(nullable = false)
    private String status;

    @Column(name = "attempt_count", nullable = false)
    @Builder.Default
    private Integer attemptCount = 1;

    @Column(name = "progress_pct", nullable = false)
    @Builder.Default
    private Integer progressPct = 0;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "started_at")
    private OffsetDateTime startedAt;

    @Column(name = "completed_at")
    private OffsetDateTime completedAt;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
