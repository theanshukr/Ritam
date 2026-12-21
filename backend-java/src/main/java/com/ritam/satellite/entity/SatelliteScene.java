package com.ritam.satellite.entity;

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
@Table(name = "satellite_scenes")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class SatelliteScene {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "scene_id", nullable = false)
    private String sceneId;

    @Column(name = "acquisition_date")
    private OffsetDateTime acquisitionDate;

    @Column(name = "cloud_cover_pct")
    private Double cloudCoverPct;

    private String source;
    private String provider;

    @Column(name = "ndvi_mean")
    private Double ndviMean;

    @Column(name = "ndvi_min")
    private Double ndviMin;

    @Column(name = "ndvi_max")
    private Double ndviMax;

    @Column(name = "image_url", columnDefinition = "TEXT")
    private String imageUrl;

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
