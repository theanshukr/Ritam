package com.ritam.treeverification.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.locationtech.jts.geom.Geometry;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "tree_comparison_assessments")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TreeComparisonAssessment {

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "historical_run_id", nullable = false)
    private UUID historicalRunId;

    @Column(name = "current_run_id", nullable = false)
    private UUID currentRunId;

    @Column(name = "comparison_status", nullable = false)
    private String comparisonStatus;

    @Column(name = "valid_coverage_pct")
    private Double validCoveragePct;

    @Column(name = "valid_comparison_area_sqm")
    private Double validComparisonAreaSqm;

    @Column(name = "excluded_area_sqm")
    private Double excludedAreaSqm;

    @JsonIgnore
    @Column(name = "valid_comparison_footprint", columnDefinition = "geometry(Geometry, 4326)")
    private Geometry validComparisonFootprint;

    @Column(name = "registration_method")
    private String registrationMethod;

    @Column(name = "registration_status")
    private String registrationStatus;

    @Column(name = "control_point_count")
    private Integer controlPointCount;

    @Column(name = "inlier_count")
    private Integer inlierCount;

    @Column(name = "residual_error_m")
    private Double residualErrorM;

    @Column(name = "registration_confidence")
    private Double registrationConfidence;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "estimated_transform_json", columnDefinition = "jsonb")
    private Map<String, Object> estimatedTransformJson;

    @Column(name = "created_by")
    private UUID createdBy;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
