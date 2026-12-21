package com.ritam.obligation.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;
import org.locationtech.jts.geom.MultiPolygon;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "environmental_obligations")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EnvironmentalObligation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "organization_id")
    private UUID organizationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ObligationCategory category;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(name = "required_target", nullable = false)
    @Builder.Default
    private Double requiredTarget = 0.0;

    @Column(name = "target_unit")
    @Builder.Default
    private String targetUnit = "TREES";

    @Column(name = "applicable_area", columnDefinition = "geometry(MultiPolygon, 4326)")
    private MultiPolygon applicableArea;

    private OffsetDateTime deadline;

    @Column(name = "verification_frequency_days")
    @Builder.Default
    private Integer verificationFrequencyDays = 90;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "compliance_criteria_json", columnDefinition = "jsonb")
    private Map<String, Object> complianceCriteriaJson;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private ObligationStatus status = ObligationStatus.PENDING;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "supporting_documents", columnDefinition = "jsonb")
    private List<String> supportingDocuments;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;
}
