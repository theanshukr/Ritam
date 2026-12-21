package com.ritam.change.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "environmental_change_comparisons")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EnvironmentalChangeComparison {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "assessment_id", nullable = false)
    private UUID assessmentId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "period_label", nullable = false)
    private String periodLabel;

    @Column(name = "window_start", nullable = false)
    private LocalDate windowStart;

    @Column(name = "window_end", nullable = false)
    private LocalDate windowEnd;

    @Column(name = "ndvi_mean")
    private Double ndviMean;

    @Column(name = "ndvi_delta_vs_baseline")
    private Double ndviDeltaVsBaseline;

    @Column(name = "decline_pct")
    private Double declinePct;

    @Column(name = "gain_pct")
    private Double gainPct;

    @Column(name = "cloud_cover_pct")
    private Double cloudCoverPct;

    @Column(name = "evidence_quality")
    private String evidenceQuality;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
