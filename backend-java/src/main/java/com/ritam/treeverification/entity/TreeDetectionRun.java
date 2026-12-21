package com.ritam.treeverification.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "tree_detection_runs")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TreeDetectionRun {

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "dataset_id", nullable = false)
    private UUID datasetId;

    @Column(name = "model_name", nullable = false)
    private String modelName;

    @Column(name = "model_version", nullable = false)
    private String modelVersion;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "inference_config_json", columnDefinition = "jsonb")
    private Map<String, Object> inferenceConfigJson;

    @Column(name = "detection_count", nullable = false)
    @Builder.Default
    private Integer detectionCount = 0;

    @Column(name = "total_crown_area_sqm")
    @Builder.Default
    private Double totalCrownAreaSqm = 0.0;

    @Column(name = "average_crown_area_sqm")
    @Builder.Default
    private Double averageCrownAreaSqm = 0.0;

    @Column(name = "median_crown_area_sqm")
    @Builder.Default
    private Double medianCrownAreaSqm = 0.0;

    @Column(name = "rejected_detections", nullable = false)
    @Builder.Default
    private Integer rejectedDetections = 0;

    @Column(name = "processing_duration_ms")
    @Builder.Default
    private Long processingDurationMs = 0L;

    @Column(name = "run_status", nullable = false)
    @Builder.Default
    private String runStatus = "COMPLETED";

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
