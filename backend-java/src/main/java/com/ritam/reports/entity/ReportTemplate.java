package com.ritam.reports.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "report_templates")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ReportTemplate {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(nullable = false)
    private String name;

    @Column(name = "department_branding")
    private String departmentBranding;

    @Column(name = "header_title")
    private String headerTitle;

    @Column(name = "footer_text", columnDefinition = "TEXT")
    private String footerText;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "required_sections_json", columnDefinition = "jsonb")
    private List<String> requiredSectionsJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "applicable_report_types_json", columnDefinition = "jsonb")
    private List<String> applicableReportTypesJson;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true;

    @Column(name = "created_by")
    private UUID createdBy;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;
}
