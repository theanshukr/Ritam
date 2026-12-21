package com.ritam.geospatial.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "geospatial_import_jobs")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class GeospatialImportJob {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "uploaded_by")
    private UUID uploadedBy;

    @Column(name = "import_format", nullable = false)
    private String importFormat;

    @Column(name = "original_filename", nullable = false)
    private String originalFilename;

    @Column(name = "object_key")
    private String objectKey;

    @Column(name = "file_hash_sha256")
    private String fileHashSha256;

    @Column(nullable = false)
    private String status;

    @Column(name = "feature_count")
    @Builder.Default
    private Integer featureCount = 0;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "error_messages_json", columnDefinition = "jsonb")
    private List<String> errorMessagesJson;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
