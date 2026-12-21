package com.ritam.geospatial.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.locationtech.jts.geom.Geometry;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "project_geometries")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ProjectGeometry {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "geometry_type", nullable = false)
    private String geometryType;

    @Column(nullable = false)
    @Builder.Default
    private String status = "CANDIDATE";

    @Column(name = "current_version_id")
    private UUID currentVersionId;

    @Column(name = "approved_geometry", columnDefinition = "geometry(Geometry, 4326)")
    private Geometry approvedGeometry;

    @Column(name = "source_crs")
    private String sourceCrs;

    @Column(name = "area_hectares")
    private Double areaHectares;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;
}
