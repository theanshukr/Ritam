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
@Table(name = "environmental_risk_ai_interpretations")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EnvironmentalRiskAiInterpretation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "risk_assessment_id", nullable = false)
    private UUID riskAssessmentId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "model_id", nullable = false)
    private String modelId;

    @Column(name = "prompt_version", nullable = false)
    private String promptVersion;

    @Column(name = "ai_status", nullable = false)
    private String aiStatus;

    @Column(name = "risk_summary", columnDefinition = "TEXT")
    private String riskSummary;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "structured_output_json", columnDefinition = "jsonb")
    private Map<String, Object> structuredOutputJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "evidence_gaps_json", columnDefinition = "jsonb")
    private List<String> evidenceGapsJson;

    @Column(name = "generation_ms")
    private Long generationMs;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
