package com.ritam.document.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "document_pages")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class DocumentPage {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "document_id", nullable = false)
    private UUID documentId;

    @Column(name = "page_number", nullable = false)
    private Integer pageNumber;

    @Column(name = "extraction_method", nullable = false)
    private String extractionMethod;

    @Column(name = "raw_text", columnDefinition = "TEXT")
    private String rawText;

    @Column(name = "normalized_text", columnDefinition = "TEXT")
    private String normalizedText;

    @Column(name = "ocr_confidence")
    private Double ocrConfidence;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "bounding_boxes_json", columnDefinition = "jsonb")
    private List<Map<String, Object>> boundingBoxesJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "tables_json", columnDefinition = "jsonb")
    private List<Map<String, Object>> tablesJson;

    @Column(name = "rotation_degrees")
    @Builder.Default
    private Integer rotationDegrees = 0;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
