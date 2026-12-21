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
@Table(name = "environmental_risk_alerts")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EnvironmentalRiskAlert {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "risk_assessment_id")
    private UUID riskAssessmentId;

    @Column(name = "obligation_id")
    private UUID obligationId;

    @Column(name = "alert_category", nullable = false)
    private String alertCategory;

    @Column(nullable = false)
    private String severity;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "evidence_references_json", columnDefinition = "jsonb")
    private List<String> evidenceReferencesJson;

    @Column(name = "detection_date", nullable = false)
    @Builder.Default
    private OffsetDateTime detectionDate = OffsetDateTime.now();

    @Column(name = "risk_contribution", nullable = false)
    @Builder.Default
    private Double riskContribution = 0.0;

    @Column(name = "recommended_action", columnDefinition = "TEXT")
    private String recommendedAction;

    @Column(name = "assigned_reviewer")
    private UUID assignedReviewer;

    @Column(nullable = false)
    @Builder.Default
    private String status = "OPEN";

    @Column(name = "resolution_notes", columnDefinition = "TEXT")
    private String resolutionNotes;

    @Column(name = "dedup_key", nullable = false)
    private String dedupKey;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;
}
