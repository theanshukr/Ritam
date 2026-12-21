package com.ritam.baseline.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;
import org.locationtech.jts.geom.MultiPolygon;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "baselines")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Baseline {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "estimated_trees")
    private Integer estimatedTrees;

    @Column(name = "green_cover_percentage")
    private Double greenCoverPercentage;

    @Column(name = "vegetation_condition")
    private String vegetationCondition;

    @Column(name = "sensitive_zones_count")
    private Integer sensitiveZonesCount;

    @Column(name = "spatial_data", columnDefinition = "geometry(MultiPolygon, 4326)")
    private MultiPolygon spatialData;

    @Column(name = "observation_date")
    private LocalDate observationDate;

    @Column(name = "ndvi_mean")
    private Double ndviMean;

    @Column(name = "ndvi_min")
    private Double ndviMin;

    @Column(name = "ndvi_max")
    private Double ndviMax;

    @Column(name = "source_imagery_ref")
    private String sourceImageryRef;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "metadata_json", columnDefinition = "jsonb")
    private Map<String, Object> metadataJson;

    @Column(name = "responsible_user_id")
    private UUID responsibleUserId;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;
}
