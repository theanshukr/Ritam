package com.ritam.change.entity;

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
@Table(name = "environmental_change_ai_interpretations")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EnvironmentalChangeAiInterpretation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "assessment_id", nullable = false)
    private UUID assessmentId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "model_id", nullable = false)
    private String modelId;

    @Column(name = "prompt_version", nullable = false)
    private String promptVersion;

    @Column(name = "ai_status", nullable = false)
    private String aiStatus;

    @Column(columnDefinition = "TEXT")
    private String summary;

    @Column(name = "vegetation_decline_explanation", columnDefinition = "TEXT")
    private String vegetationDeclineExplanation;

    @Column(columnDefinition = "TEXT")
    private String implications;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "structured_output_json", columnDefinition = "jsonb")
    private Map<String, Object> structuredOutputJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "evidence_gaps_json", columnDefinition = "jsonb")
    private List<String> evidenceGapsJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "recommended_checks_json", columnDefinition = "jsonb")
    private List<String> recommendedChecksJson;

    @Column(name = "generation_ms")
    private Long generationMs;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
