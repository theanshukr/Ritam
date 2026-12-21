package com.ritam.compliance.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "compliance_obligation_results")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ComplianceObligationResult {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "compliance_assessment_id", nullable = false)
    private UUID complianceAssessmentId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "obligation_id", nullable = false)
    private UUID obligationId;

    @Column(name = "rule_type", nullable = false)
    private String ruleType;

    @Column(name = "required_target")
    private Double requiredTarget;

    @Column(name = "target_unit")
    private String targetUnit;

    @Column(name = "verified_achievement")
    private Double verifiedAchievement;

    @Column(name = "calculated_pct")
    private Double calculatedPct;

    @Column(name = "calculation_method")
    private String calculationMethod;

    @Column(name = "compliance_status", nullable = false)
    private String complianceStatus;

    @Column(name = "evidence_sufficiency", nullable = false)
    private String evidenceSufficiency;

    @Column(name = "risk_category")
    private String riskCategory;

    private OffsetDateTime deadline;

    @Column(columnDefinition = "TEXT")
    private String explanation;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
