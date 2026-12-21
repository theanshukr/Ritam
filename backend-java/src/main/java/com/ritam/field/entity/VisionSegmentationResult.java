package com.ritam.field.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.locationtech.jts.geom.Geometry;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "vision_segmentation_results")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class VisionSegmentationResult {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "vision_job_id", nullable = false)
    private UUID visionJobId;

    @Column(name = "evidence_record_id", nullable = false)
    private UUID evidenceRecordId;

    @Column(name = "prompt_index", nullable = false)
    private Integer promptIndex;

    @Column(name = "area_pixels", nullable = false)
    private Integer areaPixels;

    @Column(name = "area_pct", nullable = false)
    private Double areaPct;

    @Column(name = "mask_source", nullable = false)
    private String maskSource;

    @Column(name = "segmentation_id_label")
    private String segmentationIdLabel;

    @Column(name = "connected_components")
    private Integer connectedComponents;

    @Column(name = "mask_quality")
    private String maskQuality;

    @JsonIgnore
    @Column(name = "crown_polygon", columnDefinition = "geometry(Geometry, 4326)")
    private Geometry crownPolygon;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
