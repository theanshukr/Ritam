package com.ritam.change.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "environmental_change_assessments")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EnvironmentalChangeAssessment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "baseline_id", nullable = false)
    private UUID baselineId;

    @Column(name = "baseline_version_id", nullable = false)
    private UUID baselineVersionId;

    @Column(name = "approved_geometry_id", nullable = false)
    private UUID approvedGeometryId;

    @Column(name = "approved_geometry_version_id", nullable = false)
    private UUID approvedGeometryVersionId;

    @Column(nullable = false)
    private String title;

    @Column(name = "comparison_mode", nullable = false)
    @Builder.Default
    private String comparisonMode = "BASELINE_VS_CURRENT";

    @Column(name = "period_start", nullable = false)
    private LocalDate periodStart;

    @Column(name = "period_end", nullable = false)
    private LocalDate periodEnd;

    @Column(name = "decline_threshold", nullable = false)
    @Builder.Default
    private Double declineThreshold = -0.15;

    @Column(name = "gain_threshold", nullable = false)
    @Builder.Default
    private Double gainThreshold = 0.15;

    @Column(nullable = false)
    @Builder.Default
    private String status = "CREATED";

    @Column(name = "evidence_quality", nullable = false)
    @Builder.Default
    private String evidenceQuality = "INSUFFICIENT_DATA";

    @Column(name = "review_status", nullable = false)
    @Builder.Default
    private String reviewStatus = "PENDING_REVIEW";

    @Column(name = "methodology_notes", columnDefinition = "TEXT")
    private String methodologyNotes;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Column(name = "reviewed_at")
    private OffsetDateTime reviewedAt;

    @Column(name = "started_at")
    private OffsetDateTime startedAt;

    @Column(name = "completed_at")
    private OffsetDateTime completedAt;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;
}
