package com.ritam.document.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "extracted_project_information")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ExtractedProjectInformation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "document_id", nullable = false)
    private UUID documentId;

    @Column(name = "extraction_id", nullable = false)
    private UUID extractionId;

    @Column(name = "project_name")
    private String projectName;

    @Column(name = "project_ref_number")
    private String projectRefNumber;

    @Column(name = "project_type")
    private String projectType;

    @Column(columnDefinition = "TEXT")
    private String description;

    private String developer;

    @Column(name = "tender_holder")
    private String tenderHolder;

    private String contractor;

    @Column(name = "executing_agency")
    private String executingAgency;

    @Column(name = "regulatory_authority")
    private String regulatoryAuthority;

    @Column(name = "ec_number")
    private String ecNumber;

    @Column(name = "clearance_category")
    private String clearanceCategory;

    private String country;
    private String state;
    private String district;
    private String subdistrict;
    private String village;
    private String block;

    @Column(name = "survey_number")
    private String surveyNumber;

    @Column(name = "plot_number")
    private String plotNumber;

    @Column(name = "forest_compartment")
    private String forestCompartment;

    @Column(name = "location_description", columnDefinition = "TEXT")
    private String locationDescription;

    @Column(name = "project_area")
    private Double projectArea;

    @Column(name = "project_area_unit")
    private String projectAreaUnit;

    @Column(name = "commencement_date")
    private String commencementDate;

    @Column(name = "completion_date")
    private String completionDate;

    @Column(name = "approval_date")
    private String approvalDate;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "vegetation_json", columnDefinition = "jsonb")
    private Map<String, Object> vegetationJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "tree_felling_json", columnDefinition = "jsonb")
    private Map<String, Object> treeFellingJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "compensatory_plantation_json", columnDefinition = "jsonb")
    private Map<String, Object> compensatoryPlantationJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "survival_requirements_json", columnDefinition = "jsonb")
    private Map<String, Object> survivalRequirementsJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "deadlines_json", columnDefinition = "jsonb")
    private List<Map<String, Object>> deadlinesJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "regulatory_references_json", columnDefinition = "jsonb")
    private List<Map<String, Object>> regulatoryReferencesJson;

    @Column(name = "review_status", nullable = false)
    @Builder.Default
    private String reviewStatus = "PENDING_REVIEW";

    @Column(name = "approved_by")
    private UUID approvedBy;

    @Column(name = "approved_at")
    private OffsetDateTime approvedAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;
}
