package com.ritam.field.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "evidence_validation_results")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EvidenceValidationResult {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "evidence_record_id", nullable = false)
    private UUID evidenceRecordId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "inspection_id")
    private UUID inspectionId;

    @Column(name = "validation_status", nullable = false)
    @Builder.Default
    private String validationStatus = "PENDING_VALIDATION";

    @Column(name = "sha256_verified", nullable = false)
    @Builder.Default
    private Boolean sha256Verified = true;

    @Column(name = "is_duplicate", nullable = false)
    @Builder.Default
    private Boolean isDuplicate = false;

    @Column(name = "gps_valid")
    private Boolean gpsValid;

    @Column(name = "within_approved_boundary")
    private Boolean withinApprovedBoundary;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "exif_metadata_json", columnDefinition = "jsonb")
    private Map<String, Object> exifMetadataJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "warnings_json", columnDefinition = "jsonb")
    private List<String> warningsJson;

    @Column(name = "validated_by")
    private UUID validatedBy;

    @Column(name = "validated_at")
    private OffsetDateTime validatedAt;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
