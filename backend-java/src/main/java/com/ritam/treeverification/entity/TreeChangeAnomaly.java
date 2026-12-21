package com.ritam.treeverification.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.locationtech.jts.geom.Geometry;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "tree_change_anomalies")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TreeChangeAnomaly {

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "historical_run_id")
    private UUID historicalRunId;

    @Column(name = "current_run_id")
    private UUID currentRunId;

    @Column(name = "anomaly_type", nullable = false)
    private String anomalyType;

    @Column(nullable = false)
    private String severity;

    @Column(nullable = false)
    @Builder.Default
    private Double confidence = 0.5;

    @Column(name = "affected_count", nullable = false)
    @Builder.Default
    private Integer affectedCount = 0;

    @JsonIgnore
    @Column(name = "change_geometry", columnDefinition = "geometry(Geometry, 4326)")
    private Geometry changeGeometry;

    @Column(name = "historical_evidence_ref", columnDefinition = "TEXT")
    private String historicalEvidenceRef;

    @Column(name = "current_evidence_ref", columnDefinition = "TEXT")
    private String currentEvidenceRef;

    @Column(name = "verification_status", nullable = false)
    @Builder.Default
    private String verificationStatus = "PENDING_REVIEW";

    @Column(name = "related_obligation_id")
    private UUID relatedObligationId;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
