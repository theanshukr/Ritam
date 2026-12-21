package com.ritam.document.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.locationtech.jts.geom.Point;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "extracted_coordinates")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ExtractedCoordinate {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "document_id")
    private UUID documentId;

    @Column(name = "project_id")
    private UUID projectId;

    @Column(name = "extraction_id")
    private UUID extractionId;

    @Column(name = "utm_zone")
    private Integer utmZone;

    @Column(name = "utm_hemisphere")
    private String utmHemisphere;

    @Column(name = "raw_coordinate_text", columnDefinition = "TEXT")
    private String rawCoordinateText;

    private Double latitude;
    private Double longitude;
    private Double easting;
    private Double northing;

    @Column(name = "source_crs")
    private String sourceCrs;

    private String datum;

    @Column(name = "coordinate_format")
    private String coordinateFormat;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private CoordinateClassification classification = CoordinateClassification.UNKNOWN;

    @Column(name = "source_page")
    private Integer sourcePage;

    @Column(name = "source_text", columnDefinition = "TEXT")
    private String sourceText;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "validation_warnings_json", columnDefinition = "jsonb")
    private List<String> validationWarningsJson;

    @JsonIgnore
    @Column(name = "normalized_point", columnDefinition = "geometry(Point, 4326)")
    private Point normalizedPoint;

    @Column(name = "review_status", nullable = false)
    @Builder.Default
    private String reviewStatus = "PENDING_REVIEW";

    @Column(name = "approved_by")
    private UUID approvedBy;

    @Column(name = "approved_at")
    private OffsetDateTime approvedAt;
}
