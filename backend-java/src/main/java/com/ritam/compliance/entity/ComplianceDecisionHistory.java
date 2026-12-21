package com.ritam.compliance.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "compliance_decision_history")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ComplianceDecisionHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "compliance_assessment_id", nullable = false)
    private UUID complianceAssessmentId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(nullable = false)
    private String action;

    @Column(name = "previous_decision_status")
    private String previousDecisionStatus;

    @Column(name = "new_decision_status", nullable = false)
    private String newDecisionStatus;

    @Column(name = "reviewer_id")
    private UUID reviewerId;

    @Column(columnDefinition = "TEXT")
    private String comments;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
