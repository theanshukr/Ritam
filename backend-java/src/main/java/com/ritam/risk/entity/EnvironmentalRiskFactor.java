package com.ritam.risk.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "environmental_risk_factors")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EnvironmentalRiskFactor {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "risk_assessment_id", nullable = false)
    private UUID riskAssessmentId;

    @Column(name = "obligation_id")
    private UUID obligationId;

    @Column(name = "factor_code", nullable = false)
    private String factorCode;

    @Column(nullable = false)
    private String severity;

    @Column(name = "contribution_score", nullable = false)
    @Builder.Default
    private Double contributionScore = 0.0;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "evidence_references_json", columnDefinition = "jsonb")
    private List<String> evidenceReferencesJson;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
