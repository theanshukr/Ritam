package com.ritam.treeverification.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.Point;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "tree_crown_detections")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TreeCrownDetection {

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "dataset_id", nullable = false)
    private UUID datasetId;

    @Column(name = "detection_run_id", nullable = false)
    private UUID detectionRunId;

    @Column(nullable = false)
    @Builder.Default
    private String label = "detected_tree_crown";

    @Column(name = "detection_confidence", nullable = false)
    private Double detectionConfidence;

    @Column(name = "crown_area_sqm", nullable = false)
    @Builder.Default
    private Double crownAreaSqm = 0.0;

    @JsonIgnore
    @Column(columnDefinition = "geometry(Point, 4326)")
    private Point centroid;

    @JsonIgnore
    @Column(name = "crown_geometry", columnDefinition = "geometry(Geometry, 4326)")
    private Geometry crownGeometry;

    @Column(name = "mask_storage_key")
    private String maskStorageKey;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
