package com.ritam.treeverification.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "tree_crown_temporal_matches")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TreeCrownTemporalMatch {

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "historical_run_id", nullable = false)
    private UUID historicalRunId;

    @Column(name = "current_run_id", nullable = false)
    private UUID currentRunId;

    @Column(name = "historical_detection_id")
    private UUID historicalDetectionId;

    @Column(name = "current_detection_id")
    private UUID currentDetectionId;

    @Column(name = "matching_score")
    private Double matchingScore;

    @Column(name = "centroid_distance_m")
    private Double centroidDistanceM;

    @Column(name = "overlap_score")
    private Double overlapScore;

    @Column(name = "temporal_status", nullable = false)
    private String temporalStatus;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
