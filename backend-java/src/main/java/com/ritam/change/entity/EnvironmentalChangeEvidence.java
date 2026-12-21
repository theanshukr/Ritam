package com.ritam.change.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "environmental_change_evidence")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EnvironmentalChangeEvidence {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "assessment_id", nullable = false)
    private UUID assessmentId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "evidence_record_id")
    private UUID evidenceRecordId;

    @Column(name = "evidence_type", nullable = false)
    private String evidenceType;

    @Column(name = "reference_key", nullable = false)
    private String referenceKey;

    @Column(name = "verification_status", nullable = false)
    @Builder.Default
    private String verificationStatus = "UNVERIFIED";

    @Column(columnDefinition = "TEXT")
    private String notes;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
