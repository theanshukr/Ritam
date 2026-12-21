package com.ritam.risk.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "obligation_fulfilment_metrics")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ObligationFulfilmentMetric {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "risk_assessment_id", nullable = false)
    private UUID riskAssessmentId;

    @Column(name = "obligation_id", nullable = false)
    private UUID obligationId;

    @Column(name = "target_quantity")
    private Double targetQuantity;

    @Column(name = "target_unit")
    private String targetUnit;

    @Column(name = "verified_quantity")
    private Double verifiedQuantity;

    @Column(name = "surviving_quantity")
    private Double survivingQuantity;

    @Column(name = "required_survival_pct")
    private Double requiredSurvivalPct;

    @Column(name = "measured_survival_pct")
    private Double measuredSurvivalPct;

    @Column(name = "fulfilment_pct")
    private Double fulfilmentPct;

    @Column(name = "calculation_formula", columnDefinition = "TEXT")
    private String calculationFormula;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
