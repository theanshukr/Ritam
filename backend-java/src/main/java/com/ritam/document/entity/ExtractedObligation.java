package com.ritam.document.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "extracted_obligations")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ExtractedObligation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "document_id", nullable = false)
    private UUID documentId;

    @Column(name = "extraction_id", nullable = false)
    private UUID extractionId;

    @Column(name = "project_id")
    private UUID projectId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(nullable = false)
    private String category;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(name = "required_action", columnDefinition = "TEXT")
    private String requiredAction;

    @Column(name = "target_quantity")
    private Double targetQuantity;

    private String unit;
    private String deadline;

    @Column(name = "verification_frequency")
    private String verificationFrequency;

    @Column(name = "applicable_location", columnDefinition = "TEXT")
    private String applicableLocation;

    @Column(name = "regulatory_reference")
    private String regulatoryReference;

    @Column(name = "source_page")
    private Integer sourcePage;

    @Column(name = "source_text", columnDefinition = "TEXT")
    private String sourceText;

    private Double confidence;

    @Column(name = "review_status", nullable = false)
    @Builder.Default
    private String reviewStatus = "PENDING_REVIEW";

    @Column(name = "promoted_obligation_id")
    private UUID promotedObligationId;

    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Column(name = "reviewed_at")
    private OffsetDateTime reviewedAt;

    @Column(name = "review_notes", columnDefinition = "TEXT")
    private String reviewNotes;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
