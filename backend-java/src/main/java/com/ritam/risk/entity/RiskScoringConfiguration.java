package com.ritam.risk.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "risk_scoring_configurations")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class RiskScoringConfiguration {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "version_label", nullable = false, unique = true)
    private String versionLabel;

    @Column(name = "fulfilment_gap_weight", nullable = false)
    @Builder.Default
    private Double fulfilmentGapWeight = 0.25;

    @Column(name = "deadline_risk_weight", nullable = false)
    @Builder.Default
    private Double deadlineRiskWeight = 0.20;

    @Column(name = "environmental_change_weight", nullable = false)
    @Builder.Default
    private Double environmentalChangeWeight = 0.20;

    @Column(name = "evidence_quality_weight", nullable = false)
    @Builder.Default
    private Double evidenceQualityWeight = 0.15;

    @Column(name = "historical_performance_weight", nullable = false)
    @Builder.Default
    private Double historicalPerformanceWeight = 0.10;

    @Column(name = "unresolved_alerts_weight", nullable = false)
    @Builder.Default
    private Double unresolvedAlertsWeight = 0.10;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
