package com.ritam.satellite.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "satellite_raster_assets")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class SatelliteRasterAsset {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "observation_id")
    private UUID observationId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "asset_type", nullable = false)
    private String assetType;

    @Column(name = "object_key", nullable = false)
    private String objectKey;

    @Column(name = "storage_url", nullable = false, columnDefinition = "TEXT")
    private String storageUrl;

    @Column(name = "file_hash_sha256", nullable = false)
    private String fileHashSha256;

    @Column(name = "file_size_bytes", nullable = false)
    private Long fileSizeBytes;

    @Builder.Default
    private String crs = "EPSG:4326";

    @Column(name = "resolution_m")
    private Double resolutionM;

    @Column(name = "nodata_value")
    private Double nodataValue;

    @Column(name = "quality_score")
    private Double qualityScore;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "processing_params_json", columnDefinition = "jsonb")
    private Map<String, Object> processingParamsJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "statistics_json", columnDefinition = "jsonb")
    private Map<String, Object> statisticsJson;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
