-- V8: Phase 7 Field Verification, Evidence Validation, Evidence Vault & Computer Vision

CREATE TABLE IF NOT EXISTS field_inspections (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    obligation_id UUID REFERENCES environmental_obligations(id) ON DELETE SET NULL,
    change_assessment_id UUID REFERENCES environmental_change_assessments(id) ON DELETE SET NULL,
    risk_alert_id UUID REFERENCES environmental_risk_alerts(id) ON DELETE SET NULL,
    title VARCHAR(255) NOT NULL,
    instructions TEXT,
    assigned_inspector_id UUID REFERENCES users(id) ON DELETE SET NULL,
    created_by UUID REFERENCES users(id) ON DELETE SET NULL,
    target_location geometry(Point, 4326),
    priority VARCHAR(30) NOT NULL DEFAULT 'MEDIUM',
    severity VARCHAR(30) NOT NULL DEFAULT 'MODERATE',
    status VARCHAR(40) NOT NULL DEFAULT 'CREATED',
    deadline TIMESTAMPTZ,
    submitted_at TIMESTAMPTZ,
    verified_by UUID REFERENCES users(id) ON DELETE SET NULL,
    verified_at TIMESTAMPTZ,
    reviewer_comments TEXT,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS ix_fi_project_id ON field_inspections(project_id);
CREATE INDEX IF NOT EXISTS ix_fi_inspector_id ON field_inspections(assigned_inspector_id);
CREATE INDEX IF NOT EXISTS idx_fi_target_location ON field_inspections USING GIST (target_location);

CREATE TABLE IF NOT EXISTS evidence_validation_results (
    id UUID PRIMARY KEY,
    evidence_record_id UUID NOT NULL REFERENCES evidence_records(id) ON DELETE CASCADE,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    inspection_id UUID REFERENCES field_inspections(id) ON DELETE SET NULL,
    validation_status VARCHAR(40) NOT NULL DEFAULT 'PENDING_VALIDATION',
    sha256_verified BOOLEAN NOT NULL DEFAULT TRUE,
    is_duplicate BOOLEAN NOT NULL DEFAULT FALSE,
    gps_valid BOOLEAN,
    within_approved_boundary BOOLEAN,
    exif_metadata_json JSONB,
    warnings_json JSONB,
    validated_by UUID REFERENCES users(id) ON DELETE SET NULL,
    validated_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_evr_evidence_id ON evidence_validation_results(evidence_record_id);

CREATE TABLE IF NOT EXISTS vision_analysis_jobs (
    id UUID PRIMARY KEY,
    evidence_record_id UUID NOT NULL REFERENCES evidence_records(id) ON DELETE CASCADE,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    detector_model_id VARCHAR(150) NOT NULL,
    detector_license VARCHAR(80) NOT NULL DEFAULT 'Apache-2.0',
    segmenter_model_id VARCHAR(150) NOT NULL,
    segmenter_license VARCHAR(80) NOT NULL DEFAULT 'Apache-2.0',
    status VARCHAR(40) NOT NULL DEFAULT 'COMPLETED',
    detection_count INTEGER NOT NULL DEFAULT 0,
    total_segmented_area_pct DOUBLE PRECISION DEFAULT 0.0,
    annotated_object_key VARCHAR(512),
    annotated_storage_url TEXT,
    ai_summary TEXT,
    scientific_disclaimer TEXT,
    raw_response_json JSONB,
    processing_ms BIGINT,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_vaj_evidence_id ON vision_analysis_jobs(evidence_record_id);

CREATE TABLE IF NOT EXISTS vision_detections (
    id UUID PRIMARY KEY,
    vision_job_id UUID NOT NULL REFERENCES vision_analysis_jobs(id) ON DELETE CASCADE,
    evidence_record_id UUID NOT NULL REFERENCES evidence_records(id) ON DELETE CASCADE,
    class_name VARCHAR(100) NOT NULL,
    confidence DOUBLE PRECISION NOT NULL,
    bbox_x1 DOUBLE PRECISION NOT NULL,
    bbox_y1 DOUBLE PRECISION NOT NULL,
    bbox_x2 DOUBLE PRECISION NOT NULL,
    bbox_y2 DOUBLE PRECISION NOT NULL,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_vd_job_id ON vision_detections(vision_job_id);

CREATE TABLE IF NOT EXISTS vision_segmentation_results (
    id UUID PRIMARY KEY,
    vision_job_id UUID NOT NULL REFERENCES vision_analysis_jobs(id) ON DELETE CASCADE,
    evidence_record_id UUID NOT NULL REFERENCES evidence_records(id) ON DELETE CASCADE,
    prompt_index INTEGER NOT NULL,
    area_pixels INTEGER NOT NULL,
    area_pct DOUBLE PRECISION NOT NULL,
    mask_source VARCHAR(60) NOT NULL,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_vsr_job_id ON vision_segmentation_results(vision_job_id);

CREATE TABLE IF NOT EXISTS evidence_obligation_links (
    id UUID PRIMARY KEY,
    evidence_record_id UUID NOT NULL REFERENCES evidence_records(id) ON DELETE CASCADE,
    obligation_id UUID NOT NULL REFERENCES environmental_obligations(id) ON DELETE CASCADE,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    inspection_id UUID REFERENCES field_inspections(id) ON DELETE SET NULL,
    linked_by UUID REFERENCES users(id) ON DELETE SET NULL,
    rationale TEXT,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    UNIQUE (evidence_record_id, obligation_id)
);
CREATE INDEX IF NOT EXISTS ix_eol_obligation_id ON evidence_obligation_links(obligation_id);

CREATE TABLE IF NOT EXISTS evidence_verification_history (
    id UUID PRIMARY KEY,
    evidence_record_id UUID NOT NULL REFERENCES evidence_records(id) ON DELETE CASCADE,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    action VARCHAR(50) NOT NULL,
    previous_status VARCHAR(50),
    new_status VARCHAR(50) NOT NULL,
    reviewer_id UUID REFERENCES users(id) ON DELETE SET NULL,
    comments TEXT,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_evh_evidence_id ON evidence_verification_history(evidence_record_id);
