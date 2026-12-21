package com.ritam.satellite.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.locationtech.jts.geom.Geometry;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "satellite_observations")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class SatelliteObservation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "scene_id", nullable = false)
    private String sceneId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SatelliteMission mission;

    @Column(name = "provider_name", nullable = false)
    private String providerName;

    @Column(name = "acquisition_date")
    private OffsetDateTime acquisitionDate;

    @Column(name = "processing_level")
    private String processingLevel;

    @Column(name = "cloud_cover_pct")
    private Double cloudCoverPct;

    private String polarization;

    @Column(name = "spatial_resolution_m")
    private Double spatialResolutionM;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "available_bands_json", columnDefinition = "jsonb")
    private List<String> availableBandsJson;

    @Column(columnDefinition = "geometry(Geometry, 4326)")
    private Geometry footprint;

    @Column(name = "access_url", columnDefinition = "TEXT")
    private String accessUrl;

    @Column(name = "availability_status", nullable = false)
    @Builder.Default
    private String availabilityStatus = "DISCOVERED";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "metadata_json", columnDefinition = "jsonb")
    private Map<String, Object> metadataJson;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
