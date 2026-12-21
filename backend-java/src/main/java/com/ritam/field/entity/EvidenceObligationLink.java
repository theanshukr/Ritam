package com.ritam.field.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "evidence_obligation_links")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EvidenceObligationLink {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "evidence_record_id", nullable = false)
    private UUID evidenceRecordId;

    @Column(name = "obligation_id", nullable = false)
    private UUID obligationId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "inspection_id")
    private UUID inspectionId;

    @Column(name = "linked_by")
    private UUID linkedBy;

    @Column(columnDefinition = "TEXT")
    private String rationale;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
