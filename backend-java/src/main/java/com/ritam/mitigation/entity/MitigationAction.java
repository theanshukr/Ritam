package com.ritam.mitigation.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.locationtech.jts.geom.Polygon;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "mitigation_actions")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class MitigationAction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "obligation_id")
    private UUID obligationId;

    @Column(name = "change_event_id")
    private UUID changeEventId;

    @Column(name = "responsible_officer_id")
    private UUID responsibleOfficerId;

    @Column(name = "action_type")
    private String actionType;

    @Column(name = "target_quantity")
    @Builder.Default
    private Integer targetQuantity = 0;

    @Column(name = "completed_quantity")
    @Builder.Default
    private Integer completedQuantity = 0;

    @Column(name = "verified_quantity")
    @Builder.Default
    private Integer verifiedQuantity = 0;

    @Column(name = "surviving_quantity")
    @Builder.Default
    private Integer survivingQuantity = 0;

    @Column(columnDefinition = "geometry(Polygon, 4326)")
    private Polygon location;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private ActionStatus status = ActionStatus.PLANNED;

    private OffsetDateTime deadline;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;
}
