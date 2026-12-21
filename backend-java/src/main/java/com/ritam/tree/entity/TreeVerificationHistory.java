package com.ritam.tree.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "tree_verification_history")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TreeVerificationHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "tree_id", nullable = false)
    private UUID treeId;

    @Column(name = "verified_by")
    private UUID verifiedBy;

    @Column(name = "verification_status", nullable = false)
    private String verificationStatus;

    @Column(name = "survival_status")
    private String survivalStatus;

    @Column(name = "health_observations", columnDefinition = "TEXT")
    private String healthObservations;

    @Column(name = "evidence_record_id")
    private UUID evidenceRecordId;

    @CreationTimestamp
    @Column(name = "verified_at", updatable = false)
    private OffsetDateTime verifiedAt;
}
