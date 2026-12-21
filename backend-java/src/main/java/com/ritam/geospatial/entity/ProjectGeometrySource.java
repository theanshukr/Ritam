package com.ritam.geospatial.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "project_geometry_sources")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ProjectGeometrySource {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_geometry_id", nullable = false)
    private UUID projectGeometryId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "document_id")
    private UUID documentId;

    @Column(name = "source_type", nullable = false)
    private String sourceType;

    @Column(name = "source_filename")
    private String sourceFilename;

    @Column(name = "object_key")
    private String objectKey;

    @Column(name = "file_hash_sha256")
    private String fileHashSha256;

    @Column(name = "original_crs")
    private String originalCrs;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "metadata_json", columnDefinition = "jsonb")
    private Map<String, Object> metadataJson;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
