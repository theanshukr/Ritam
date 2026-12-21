package com.ritam.treeverification.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "tree_verification_reviews")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TreeVerificationReview {

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "anomaly_id", nullable = false)
    private UUID anomalyId;

    @Column(name = "reviewer_id")
    private UUID reviewerId;

    @Column(name = "review_status", nullable = false)
    private String reviewStatus;

    @Column(name = "previous_status")
    private String previousStatus;

    @Column(name = "new_status", nullable = false)
    private String newStatus;

    @Column(columnDefinition = "TEXT")
    private String comments;

    @Column(name = "evidence_reference", columnDefinition = "TEXT")
    private String evidenceReference;

    @CreationTimestamp
    @Column(name = "reviewed_at", updatable = false)
    private OffsetDateTime reviewedAt;
}
