package com.ritam.digitaltwin.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "digital_twin_snapshots")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class DigitalTwinSnapshot {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "snapshot_label", nullable = false)
    private String snapshotLabel;

    @Column(name = "overall_compliance_status")
    private String overallComplianceStatus;

    @Column(name = "overall_risk_score")
    private Double overallRiskScore;

    @Column(name = "latest_ndvi_mean")
    private Double latestNdviMean;

    @Column(name = "ndvi_delta_mean")
    private Double ndviDeltaMean;

    @Column(name = "total_obligations", nullable = false)
    @Builder.Default
    private Integer totalObligations = 0;

    @Column(name = "compliant_obligations", nullable = false)
    @Builder.Default
    private Integer compliantObligations = 0;

    @Column(name = "open_risk_alerts", nullable = false)
    @Builder.Default
    private Integer openRiskAlerts = 0;

    @Column(name = "verified_evidence_count", nullable = false)
    @Builder.Default
    private Integer verifiedEvidenceCount = 0;

    @Column(name = "methodology_version", nullable = false)
    @Builder.Default
    private String methodologyVersion = "v1.0";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "snapshot_json", columnDefinition = "jsonb")
    private Map<String, Object> snapshotJson;

    @Column(name = "created_by")
    private UUID createdBy;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
