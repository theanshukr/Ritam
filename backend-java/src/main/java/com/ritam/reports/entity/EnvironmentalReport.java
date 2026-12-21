package com.ritam.reports.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "environmental_reports")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EnvironmentalReport {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "template_id")
    private UUID templateId;

    @Column(name = "report_type", nullable = false)
    private String reportType;

    @Column(nullable = false)
    private String title;

    @Column(name = "version_number", nullable = false)
    @Builder.Default
    private Integer versionNumber = 1;

    @Column(name = "previous_version_id")
    private UUID previousVersionId;

    @Column(name = "review_status", nullable = false)
    @Builder.Default
    private String reviewStatus = "DRAFT";

    @Column(name = "is_archived", nullable = false)
    @Builder.Default
    private Boolean isArchived = false;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "source_references_json", columnDefinition = "jsonb")
    private Map<String, Object> sourceReferencesJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "report_payload_json", columnDefinition = "jsonb")
    private Map<String, Object> reportPayloadJson;

    @Column(name = "ai_summary", columnDefinition = "TEXT")
    private String aiSummary;

    @Column(name = "storage_object_key")
    private String storageObjectKey;

    @Column(name = "file_hash_sha256")
    private String fileHashSha256;

    @Column(name = "generated_by")
    private UUID generatedBy;

    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Column(name = "reviewed_at")
    private OffsetDateTime reviewedAt;

    @Column(name = "review_comments", columnDefinition = "TEXT")
    private String reviewComments;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;
}
