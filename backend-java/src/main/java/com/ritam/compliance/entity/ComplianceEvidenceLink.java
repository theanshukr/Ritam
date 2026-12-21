package com.ritam.compliance.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "compliance_evidence_links")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ComplianceEvidenceLink {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "compliance_assessment_id", nullable = false)
    private UUID complianceAssessmentId;

    @Column(name = "obligation_id", nullable = false)
    private UUID obligationId;

    @Column(name = "evidence_source_phase", nullable = false)
    private String evidenceSourcePhase;

    @Column(name = "evidence_type", nullable = false)
    private String evidenceType;

    @Column(name = "reference_id", nullable = false)
    private String referenceId;

    @Column(name = "verification_status", nullable = false)
    private String verificationStatus;

    @Column(name = "provenance_note", columnDefinition = "TEXT")
    private String provenanceNote;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
