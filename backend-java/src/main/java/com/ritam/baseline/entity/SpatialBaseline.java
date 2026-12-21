package com.ritam.baseline.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "spatial_baselines")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class SpatialBaseline {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "approved_geometry_id")
    private UUID approvedGeometryId;

    @Column(name = "approved_geometry_version_id")
    private UUID approvedGeometryVersionId;

    @Column(name = "baseline_period_start", nullable = false)
    private LocalDate baselinePeriodStart;

    @Column(name = "baseline_period_end", nullable = false)
    private LocalDate baselinePeriodEnd;

    @Column(name = "ec_approval_date")
    private LocalDate ecApprovalDate;

    @Column(name = "project_commencement_date")
    private LocalDate projectCommencementDate;

    @Column(nullable = false)
    @Builder.Default
    private String status = "DRAFT";

    @Column(name = "current_version_id")
    private UUID currentVersionId;

    @Column(name = "quality_flag", nullable = false)
    @Builder.Default
    private String qualityFlag = "SUFFICIENT";

    @Column(name = "created_by")
    private UUID createdBy;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;
}
