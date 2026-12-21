package com.ritam.treeverification.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.locationtech.jts.geom.Geometry;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "tree_verification_datasets")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TreeVerificationDataset {

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "dataset_type", nullable = false)
    private String datasetType;

    @Column(name = "capture_date", nullable = false)
    private LocalDate captureDate;

    @Column(name = "source_provider", nullable = false)
    private String sourceProvider;

    @Column(name = "original_filename", nullable = false)
    private String originalFilename;

    @Column(name = "image_storage_key", nullable = false)
    private String imageStorageKey;

    @Column(name = "image_storage_url", nullable = false, columnDefinition = "TEXT")
    private String imageStorageUrl;

    @Column(name = "image_checksum_sha256", nullable = false)
    private String imageChecksumSha256;

    @Column(name = "image_gsd_m")
    private Double imageGsdM;

    private String crs;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "geotransform_json", columnDefinition = "jsonb")
    private Map<String, Object> geotransformJson;

    @Column(name = "imagery_quality_status", nullable = false)
    @Builder.Default
    private String imageryQualityStatus = "PENDING_VALIDATION";

    @Column(name = "routing_target")
    private String routingTarget;

    @Column(name = "processing_status", nullable = false)
    @Builder.Default
    private String processingStatus = "UPLOADED";

    @JsonIgnore
    @Column(columnDefinition = "geometry(Geometry, 4326)")
    private Geometry footprint;

    @JsonIgnore
    @Column(name = "valid_footprint", columnDefinition = "geometry(Geometry, 4326)")
    private Geometry validFootprint;

    @JsonIgnore
    @Column(name = "excluded_nodata_footprint", columnDefinition = "geometry(Geometry, 4326)")
    private Geometry excludedNodataFootprint;

    @Column(name = "valid_coverage_pct")
    private Double validCoveragePct;

    @Column(name = "created_by")
    private UUID createdBy;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
