package com.ritam.baseline.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "spatial_baseline_versions")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class SpatialBaselineVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "spatial_baseline_id", nullable = false)
    private UUID spatialBaselineId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "version_number", nullable = false)
    private Integer versionNumber;

    @Column(name = "previous_version_id")
    private UUID previousVersionId;

    @Column(name = "observation_count", nullable = false)
    @Builder.Default
    private Integer observationCount = 0;

    @Column(name = "avg_cloud_cover_pct")
    private Double avgCloudCoverPct;

    @Column(name = "spatial_resolution_m")
    private Double spatialResolutionM;

    @Builder.Default
    private String crs = "EPSG:4326";

    @Column(name = "ndvi_mean")
    private Double ndviMean;

    @Column(name = "ndvi_min")
    private Double ndviMin;

    @Column(name = "ndvi_max")
    private Double ndviMax;

    @Column(name = "vegetation_coverage_pct")
    private Double vegetationCoveragePct;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "vegetation_density_json", columnDefinition = "jsonb")
    private Map<String, Object> vegetationDensityJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "land_cover_json", columnDefinition = "jsonb")
    private Map<String, Object> landCoverJson;

    @Column(name = "water_coverage_pct")
    private Double waterCoveragePct;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "terrain_stats_json", columnDefinition = "jsonb")
    private Map<String, Object> terrainStatsJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "formulas_json", columnDefinition = "jsonb")
    private Map<String, Object> formulasJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "processing_params_json", columnDefinition = "jsonb")
    private Map<String, Object> processingParamsJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "source_observation_ids_json", columnDefinition = "jsonb")
    private List<String> sourceObservationIdsJson;

    @Column(name = "quality_notes", columnDefinition = "TEXT")
    private String qualityNotes;

    @Column(name = "created_by")
    private UUID createdBy;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
