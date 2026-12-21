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
@Table(name = "environmental_change_metrics")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EnvironmentalChangeMetric {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "assessment_id", nullable = false)
    private UUID assessmentId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "baseline_ndvi_mean")
    private Double baselineNdviMean;

    @Column(name = "baseline_ndvi_median")
    private Double baselineNdviMedian;

    @Column(name = "baseline_ndvi_min")
    private Double baselineNdviMin;

    @Column(name = "baseline_ndvi_max")
    private Double baselineNdviMax;

    @Column(name = "baseline_ndvi_std")
    private Double baselineNdviStd;

    @Column(name = "current_ndvi_mean")
    private Double currentNdviMean;

    @Column(name = "current_ndvi_median")
    private Double currentNdviMedian;

    @Column(name = "current_ndvi_min")
    private Double currentNdviMin;

    @Column(name = "current_ndvi_max")
    private Double currentNdviMax;

    @Column(name = "current_ndvi_std")
    private Double currentNdviStd;

    @Column(name = "ndvi_delta_mean")
    private Double ndviDeltaMean;

    @Column(name = "ndvi_delta_median")
    private Double ndviDeltaMedian;

    @Column(name = "valid_pixel_count", nullable = false)
    @Builder.Default
    private Integer validPixelCount = 0;

    @Column(name = "total_pixel_count", nullable = false)
    @Builder.Default
    private Integer totalPixelCount = 0;

    @Column(name = "valid_coverage_pct", nullable = false)
    @Builder.Default
    private Double validCoveragePct = 0.0;

    @Column(name = "decline_pct", nullable = false)
    @Builder.Default
    private Double declinePct = 0.0;

    @Column(name = "gain_pct", nullable = false)
    @Builder.Default
    private Double gainPct = 0.0;

    @Column(name = "stable_pct", nullable = false)
    @Builder.Default
    private Double stablePct = 0.0;

    @Column(name = "estimated_decline_area_ha", nullable = false)
    @Builder.Default
    private Double estimatedDeclineAreaHa = 0.0;

    @Column(name = "estimated_gain_area_ha", nullable = false)
    @Builder.Default
    private Double estimatedGainAreaHa = 0.0;

    @Column(name = "estimated_stable_area_ha", nullable = false)
    @Builder.Default
    private Double estimatedStableAreaHa = 0.0;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "water_metrics_json", columnDefinition = "jsonb")
    private Map<String, Object> waterMetricsJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "land_cover_transitions_json", columnDefinition = "jsonb")
    private Map<String, Object> landCoverTransitionsJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "sar_indicators_json", columnDefinition = "jsonb")
    private Map<String, Object> sarIndicatorsJson;

    private String formula;

    @Column(name = "processing_version")
    @Builder.Default
    private String processingVersion = "1.0";

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
