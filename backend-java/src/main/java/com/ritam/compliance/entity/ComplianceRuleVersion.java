package com.ritam.compliance.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "compliance_rule_versions")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ComplianceRuleVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "version_label", nullable = false, unique = true)
    private String versionLabel;

    @Column(name = "default_plantation_threshold_pct", nullable = false)
    @Builder.Default
    private Double defaultPlantationThresholdPct = 100.0;

    @Column(name = "default_survival_threshold_pct", nullable = false)
    @Builder.Default
    private Double defaultSurvivalThresholdPct = 75.0;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
