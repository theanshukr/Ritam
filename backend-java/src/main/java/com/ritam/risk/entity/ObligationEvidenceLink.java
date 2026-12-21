package com.ritam.risk.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "obligation_evidence_links")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ObligationEvidenceLink {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "risk_assessment_id", nullable = false)
    private UUID riskAssessmentId;

    @Column(name = "obligation_id", nullable = false)
    private UUID obligationId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "evidence_id", nullable = false)
    private String evidenceId;

    @Column(name = "evidence_type", nullable = false)
    private String evidenceType;

    @Column(name = "source_system", nullable = false)
    private String sourceSystem;

    @Column(name = "observation_date")
    private OffsetDateTime observationDate;

    @Column(name = "spatial_relevance", nullable = false)
    private String spatialRelevance;

    @Column(name = "temporal_relevance", nullable = false)
    private String temporalRelevance;

    @Column(name = "verification_status", nullable = false)
    private String verificationStatus;

    @Column(name = "evidence_quality", nullable = false)
    private String evidenceQuality;

    @Column(name = "relationship_rationale", columnDefinition = "TEXT")
    private String relationshipRationale;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
