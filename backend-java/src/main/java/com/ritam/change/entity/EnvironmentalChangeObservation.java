package com.ritam.change.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "environmental_change_observations")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EnvironmentalChangeObservation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "assessment_id", nullable = false)
    private UUID assessmentId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "satellite_observation_id")
    private UUID satelliteObservationId;

    @Column(name = "observation_role", nullable = false)
    private String observationRole;

    @Column(nullable = false)
    private String mission;

    @Column(name = "scene_id", nullable = false)
    private String sceneId;

    @Column(name = "acquisition_date")
    private OffsetDateTime acquisitionDate;

    @Column(name = "cloud_cover_pct")
    private Double cloudCoverPct;

    @Column(name = "valid_pixel_pct")
    private Double validPixelPct;

    @Column(name = "spatial_resolution_m")
    private Double spatialResolutionM;

    @Builder.Default
    private String crs = "EPSG:4326";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "metadata_json", columnDefinition = "jsonb")
    private Map<String, Object> metadataJson;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
