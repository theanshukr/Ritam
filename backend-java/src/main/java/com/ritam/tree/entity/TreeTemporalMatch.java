package com.ritam.tree.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.locationtech.jts.geom.Geometry;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "tree_temporal_matches")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TreeTemporalMatch {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "baseline_stage_id")
    private UUID baselineStageId;

    @Column(name = "comparison_stage_id", nullable = false)
    private UUID comparisonStageId;

    @Column(name = "tree_identity_id")
    private UUID treeIdentityId;

    @Column(nullable = false)
    private String classification;

    @Column(name = "spatial_distance_m")
    private Double spatialDistanceM;

    @JsonIgnore
    @Column(name = "crown_geometry", columnDefinition = "geometry(Geometry, 4326)")
    private Geometry crownGeometry;

    @Column(name = "uncertainty_reason", columnDefinition = "TEXT")
    private String uncertaintyReason;

    @Column(name = "verification_status", nullable = false)
    @Builder.Default
    private String verificationStatus = "PENDING_REVIEW";

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
