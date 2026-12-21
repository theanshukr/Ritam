package com.ritam.geospatial.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.locationtech.jts.geom.Geometry;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "project_geometry_versions")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ProjectGeometryVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_geometry_id", nullable = false)
    private UUID projectGeometryId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "version_number", nullable = false)
    private Integer versionNumber;

    @Column(name = "previous_version_id")
    private UUID previousVersionId;

    @Column(name = "geometry_data", columnDefinition = "geometry(Geometry, 4326)")
    private Geometry geometryData;

    @Column(name = "source_crs")
    private String sourceCrs;

    @Column(name = "area_hectares")
    private Double areaHectares;

    @Column(name = "source_type", nullable = false)
    private String sourceType;

    @Column(name = "validation_status", nullable = false)
    @Builder.Default
    private String validationStatus = "VALID";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "validation_warnings_json", columnDefinition = "jsonb")
    private List<String> validationWarningsJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "correction_suggestions_json", columnDefinition = "jsonb")
    private List<String> correctionSuggestionsJson;

    @Column(name = "created_by")
    private UUID createdBy;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
