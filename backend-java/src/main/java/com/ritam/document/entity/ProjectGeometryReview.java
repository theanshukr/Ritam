package com.ritam.document.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.locationtech.jts.geom.MultiPolygon;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "project_geometry_reviews")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ProjectGeometryReview {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "document_id", nullable = false)
    private UUID documentId;

    @Column(name = "project_id")
    private UUID projectId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "generated_geometry", columnDefinition = "geometry(MultiPolygon, 4326)")
    private MultiPolygon generatedGeometry;

    @Column(name = "source_crs")
    private String sourceCrs;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "validation_warnings_json", columnDefinition = "jsonb")
    private List<String> validationWarningsJson;

    @Column(name = "review_status", nullable = false)
    @Builder.Default
    private String reviewStatus = "PENDING_REVIEW";

    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Column(name = "reviewed_at")
    private OffsetDateTime reviewedAt;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
