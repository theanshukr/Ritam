package com.ritam.change.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.locationtech.jts.geom.Geometry;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "environmental_change_zones")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EnvironmentalChangeZone {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "assessment_id", nullable = false)
    private UUID assessmentId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "zone_type", nullable = false)
    private String zoneType;

    @Column(name = "scientific_classification", nullable = false)
    @Builder.Default
    private String scientificClassification = "OBSERVED_VEGETATION_DECLINE";

    @Column(nullable = false)
    private String severity;

    @Column(name = "mean_ndvi_delta")
    private Double meanNdviDelta;

    @Column(name = "estimated_area_ha")
    private Double estimatedAreaHa;

    @Column(name = "is_persistent", nullable = false)
    @Builder.Default
    private Boolean isPersistent = false;

    @Column(columnDefinition = "geometry(Geometry, 4326)")
    private Geometry geometry;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
