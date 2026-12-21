package com.ritam.compliance.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "compliance_assessments")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ComplianceAssessment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "rule_version_id", nullable = false)
    private UUID ruleVersionId;

    @Column(name = "overall_status", nullable = false)
    @Builder.Default
    private String overallStatus = "PENDING_VERIFICATION";

    @Column(name = "decision_status", nullable = false)
    @Builder.Default
    private String decisionStatus = "GENERATED";

    @Column(name = "total_obligations", nullable = false)
    @Builder.Default
    private Integer totalObligations = 0;

    @Column(name = "compliant_count", nullable = false)
    @Builder.Default
    private Integer compliantCount = 0;

    @Column(name = "partially_compliant_count", nullable = false)
    @Builder.Default
    private Integer partiallyCompliantCount = 0;

    @Column(name = "non_compliant_count", nullable = false)
    @Builder.Default
    private Integer nonCompliantCount = 0;

    @Column(name = "pending_verification_count", nullable = false)
    @Builder.Default
    private Integer pendingVerificationCount = 0;

    @Column(name = "insufficient_evidence_count", nullable = false)
    @Builder.Default
    private Integer insufficientEvidenceCount = 0;

    @Column(name = "overdue_count", nullable = false)
    @Builder.Default
    private Integer overdueCount = 0;

    @Column(name = "not_assessable_count", nullable = false)
    @Builder.Default
    private Integer notAssessableCount = 0;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Column(name = "reviewed_at")
    private OffsetDateTime reviewedAt;

    @Column(name = "authority_comments", columnDefinition = "TEXT")
    private String authorityComments;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;
}
