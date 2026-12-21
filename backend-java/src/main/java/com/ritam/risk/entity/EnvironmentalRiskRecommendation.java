package com.ritam.risk.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "environmental_risk_recommendations")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EnvironmentalRiskRecommendation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "risk_assessment_id", nullable = false)
    private UUID riskAssessmentId;

    @Column(name = "obligation_id")
    private UUID obligationId;

    @Column(name = "action_type", nullable = false)
    private String actionType;

    @Column(nullable = false)
    private String priority;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String reason;

    @Column(nullable = false)
    @Builder.Default
    private String source = "DETERMINISTIC";

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
