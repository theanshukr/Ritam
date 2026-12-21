package com.ritam.field.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.locationtech.jts.geom.Point;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "field_inspections")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class FieldInspection {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "obligation_id")
    private UUID obligationId;

    @Column(name = "change_assessment_id")
    private UUID changeAssessmentId;

    @Column(name = "risk_alert_id")
    private UUID riskAlertId;

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String instructions;

    @Column(name = "assigned_inspector_id")
    private UUID assignedInspectorId;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "target_location", columnDefinition = "geometry(Point, 4326)")
    private Point targetLocation;

    @Column(nullable = false)
    @Builder.Default
    private String priority = "MEDIUM";

    @Column(nullable = false)
    @Builder.Default
    private String severity = "MODERATE";

    @Column(nullable = false)
    @Builder.Default
    private String status = "CREATED";

    private OffsetDateTime deadline;

    @Column(name = "submitted_at")
    private OffsetDateTime submittedAt;

    @Column(name = "verified_by")
    private UUID verifiedBy;

    @Column(name = "verified_at")
    private OffsetDateTime verifiedAt;

    @Column(name = "reviewer_comments", columnDefinition = "TEXT")
    private String reviewerComments;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;
}
