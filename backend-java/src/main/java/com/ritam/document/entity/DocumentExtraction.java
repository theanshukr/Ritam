package com.ritam.document.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "document_extractions")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class DocumentExtraction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "document_id", nullable = false)
    private UUID documentId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "model_id")
    private String modelId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "raw_json", columnDefinition = "jsonb")
    private Map<String, Object> rawJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "missing_information_json", columnDefinition = "jsonb")
    private List<String> missingInformationJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "contradictions_json", columnDefinition = "jsonb")
    private List<Map<String, Object>> contradictionsJson;

    @Column(name = "overall_confidence")
    private Double overallConfidence;

    @Column(name = "review_status", nullable = false)
    @Builder.Default
    private String reviewStatus = "PENDING_REVIEW";

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;
}
