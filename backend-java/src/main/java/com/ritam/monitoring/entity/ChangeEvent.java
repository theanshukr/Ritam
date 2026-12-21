package com.ritam.monitoring.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;
import org.locationtech.jts.geom.Polygon;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "change_events")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ChangeEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    private String indicator;

    @Column(name = "change_type")
    private String changeType;

    private String severity;
    private Double confidence;

    @Builder.Default
    private String status = "POTENTIAL_CHANGE";

    @Column(columnDefinition = "geometry(Polygon, 4326)")
    private Polygon location;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "evidence_data", columnDefinition = "jsonb")
    private Map<String, Object> evidenceData;

    @Column(name = "baseline_date_from")
    private LocalDate baselineDateFrom;

    @Column(name = "baseline_date_to")
    private LocalDate baselineDateTo;

    @Column(name = "current_date_from")
    private LocalDate currentDateFrom;

    @Column(name = "current_date_to")
    private LocalDate currentDateTo;

    @Column(name = "ndvi_delta")
    private Double ndviDelta;

    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Column(name = "reviewed_at")
    private OffsetDateTime reviewedAt;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;
}
