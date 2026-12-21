package com.ritam.field.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "vision_analysis_jobs")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class VisionAnalysisJob {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "evidence_record_id", nullable = false)
    private UUID evidenceRecordId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "detector_model_id", nullable = false)
    private String detectorModelId;

    @Column(name = "detector_license", nullable = false)
    @Builder.Default
    private String detectorLicense = "Apache-2.0";

    @Column(name = "model_version")
    private String modelVersion;

    @Column(name = "model_mode")
    private String modelMode;

    @Column(name = "input_mode")
    private String inputMode;

    @Column(name = "pipeline_status")
    private String pipelineStatus;

    @Column(name = "tree_count", nullable = false)
    @Builder.Default
    private Integer treeCount = 0;

    @Column(name = "georeferencing_available", nullable = false)
    @Builder.Default
    private Boolean georeferencingAvailable = false;

    @Column(name = "uncertainty_indicator")
    private String uncertaintyIndicator;

    @Column(name = "source_crs")
    private String sourceCrs;

    @Column(name = "segmenter_model_id", nullable = false)
    private String segmenterModelId;

    @Column(name = "segmenter_license", nullable = false)
    @Builder.Default
    private String segmenterLicense = "Apache-2.0";

    @Column(nullable = false)
    @Builder.Default
    private String status = "COMPLETED";

    @Column(name = "detection_count", nullable = false)
    @Builder.Default
    private Integer detectionCount = 0;

    @Column(name = "total_segmented_area_pct")
    @Builder.Default
    private Double totalSegmentedAreaPct = 0.0;

    @Column(name = "annotated_object_key")
    private String annotatedObjectKey;

    @Column(name = "annotated_storage_url", columnDefinition = "TEXT")
    private String annotatedStorageUrl;

    @Column(name = "ai_summary", columnDefinition = "TEXT")
    private String aiSummary;

    @Column(name = "scientific_disclaimer", columnDefinition = "TEXT")
    private String scientificDisclaimer;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "raw_response_json", columnDefinition = "jsonb")
    private Map<String, Object> rawResponseJson;

    @Column(name = "processing_ms")
    private Long processingMs;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
