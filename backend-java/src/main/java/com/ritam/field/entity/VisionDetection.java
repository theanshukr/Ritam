package com.ritam.field.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "vision_detections")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class VisionDetection {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "vision_job_id", nullable = false)
    private UUID visionJobId;

    @Column(name = "evidence_record_id", nullable = false)
    private UUID evidenceRecordId;

    @Column(name = "class_name", nullable = false)
    private String className;

    @Column(name = "detection_id_label")
    private String detectionIdLabel;

    @Column(name = "is_tree_class", nullable = false)
    @Builder.Default
    private Boolean isTreeClass = false;

    @Column(name = "tree_identity_id")
    private UUID treeIdentityId;

    @Column(nullable = false)
    private Double confidence;

    @Column(name = "bbox_x1", nullable = false)
    private Double bboxX1;

    @Column(name = "bbox_y1", nullable = false)
    private Double bboxY1;

    @Column(name = "bbox_x2", nullable = false)
    private Double bboxX2;

    @Column(name = "bbox_y2", nullable = false)
    private Double bboxY2;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
