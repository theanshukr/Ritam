package com.ritam.tree.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "tree_observation_stages")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TreeObservationStage {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "evidence_record_id")
    private UUID evidenceRecordId;

    @Column(name = "vision_job_id")
    private UUID visionJobId;

    @Column(name = "observation_stage", nullable = false)
    private String observationStage;

    @Column(name = "observation_date", nullable = false)
    private LocalDate observationDate;

    @Column(name = "imagery_source", nullable = false)
    private String imagerySource;

    @Column(name = "spatial_resolution_m")
    private Double spatialResolutionM;

    @Column(nullable = false)
    @Builder.Default
    private Boolean georeferenced = false;

    @Column(name = "detected_tree_count", nullable = false)
    @Builder.Default
    private Integer detectedTreeCount = 0;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @Column(name = "created_by")
    private UUID createdBy;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
