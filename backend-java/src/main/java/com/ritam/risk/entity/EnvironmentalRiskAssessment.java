package com.ritam.risk.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "environmental_risk_assessments")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EnvironmentalRiskAssessment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "scoring_config_id", nullable = false)
    private UUID scoringConfigId;

    @Column(name = "change_assessment_id")
    private UUID changeAssessmentId;

    @Column(name = "overall_risk_score", nullable = false)
    @Builder.Default
    private Double overallRiskScore = 0.0;

    @Column(name = "risk_category", nullable = false)
    @Builder.Default
    private String riskCategory = "LOW";

    @Column(name = "obligations_assessed", nullable = false)
    @Builder.Default
    private Integer obligationsAssessed = 0;

    @Column(name = "critical_obligations", nullable = false)
    @Builder.Default
    private Integer criticalObligations = 0;

    @Column(name = "high_risk_obligations", nullable = false)
    @Builder.Default
    private Integer highRiskObligations = 0;

    @Column(name = "overdue_obligations", nullable = false)
    @Builder.Default
    private Integer overdueObligations = 0;

    @Column(name = "insufficient_evidence_obligations", nullable = false)
    @Builder.Default
    private Integer insufficientEvidenceObligations = 0;

    @Column(name = "assessment_completeness_pct", nullable = false)
    @Builder.Default
    private Double assessmentCompletenessPct = 0.0;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "unavailable_dimensions_json", columnDefinition = "jsonb")
    private List<String> unavailableDimensionsJson;

    @Column(nullable = false)
    @Builder.Default
    private String status = "DRAFT";

    @Column(name = "review_status", nullable = false)
    @Builder.Default
    private String reviewStatus = "PENDING_REVIEW";

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Column(name = "reviewed_at")
    private OffsetDateTime reviewedAt;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;
}
