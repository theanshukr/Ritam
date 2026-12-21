package com.ritam.risk.entity;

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
@Table(name = "obligation_risk_assessments")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ObligationRiskAssessment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "risk_assessment_id", nullable = false)
    private UUID riskAssessmentId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "obligation_id", nullable = false)
    private UUID obligationId;

    @Column(name = "normalized_type", nullable = false)
    private String normalizedType;

    @Column(name = "fulfilment_status", nullable = false)
    private String fulfilmentStatus;

    @Column(name = "fulfilment_pct")
    private Double fulfilmentPct;

    @Column(name = "survival_rate_pct")
    private Double survivalRatePct;

    @Column(name = "remaining_days")
    private Long remainingDays;

    @Column(name = "overdue_days")
    private Long overdueDays;

    @Column(name = "risk_score", nullable = false)
    @Builder.Default
    private Double riskScore = 0.0;

    @Column(name = "risk_category", nullable = false)
    @Builder.Default
    private String riskCategory = "LOW";

    @Column(name = "evidence_sufficiency", nullable = false)
    @Builder.Default
    private String evidenceSufficiency = "INSUFFICIENT_EVIDENCE";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "dimension_scores_json", columnDefinition = "jsonb")
    private Map<String, Double> dimensionScoresJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "unavailable_dimensions_json", columnDefinition = "jsonb")
    private List<String> unavailableDimensionsJson;

    @Column(columnDefinition = "TEXT")
    private String explanation;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
