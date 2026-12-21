package com.ritam.tree.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.locationtech.jts.geom.Point;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "tree_identities")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TreeIdentity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "tree_tag", unique = true)
    private String treeTag;

    @Column(name = "project_id")
    private UUID projectId;

    @Column(name = "mitigation_action_id", nullable = false)
    private UUID mitigationActionId;

    private String species;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private TreeStatus status = TreeStatus.HEALTHY;

    @Column(columnDefinition = "geometry(Point, 4326)")
    private Point location;

    @Column(name = "plantation_date")
    private LocalDate plantationDate;

    @Column(name = "photo_url", columnDefinition = "TEXT")
    private String photoUrl;

    @Column(name = "verification_status")
    @Builder.Default
    private String verificationStatus = "PENDING";

    @Column(name = "health_observations", columnDefinition = "TEXT")
    private String healthObservations;

    @Column(name = "survival_status")
    @Builder.Default
    private String survivalStatus = "ALIVE";

    @Column(name = "last_verified")
    private OffsetDateTime lastVerified;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;
}
