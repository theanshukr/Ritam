-- V3: Phase 1 AI Document Intelligence Pipeline Tables (PostgreSQL + PostGIS)

CREATE TABLE IF NOT EXISTS project_documents (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    project_id UUID REFERENCES projects(id) ON DELETE SET NULL,
    uploaded_by UUID REFERENCES users(id) ON DELETE SET NULL,
    original_filename VARCHAR(512) NOT NULL,
    mime_type VARCHAR(150),
    file_size_bytes BIGINT NOT NULL,
    file_hash_sha256 VARCHAR(128) NOT NULL,
    object_key VARCHAR(512) NOT NULL,
    storage_url TEXT NOT NULL,
    document_category VARCHAR(100) NOT NULL,
    processing_status VARCHAR(50) NOT NULL DEFAULT 'UPLOADED',
    page_count INTEGER,
    uploaded_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS ix_project_documents_org_id ON project_documents(organization_id);
CREATE INDEX IF NOT EXISTS ix_project_documents_project_id ON project_documents(project_id);
CREATE INDEX IF NOT EXISTS ix_project_documents_status ON project_documents(processing_status);

CREATE TABLE IF NOT EXISTS document_pages (
    id UUID PRIMARY KEY,
    document_id UUID NOT NULL REFERENCES project_documents(id) ON DELETE CASCADE,
    page_number INTEGER NOT NULL,
    extraction_method VARCHAR(50) NOT NULL,
    raw_text TEXT,
    normalized_text TEXT,
    ocr_confidence DOUBLE PRECISION,
    bounding_boxes_json JSONB,
    tables_json JSONB,
    rotation_degrees INTEGER DEFAULT 0,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_document_pages_doc_id ON document_pages(document_id, page_number);

CREATE TABLE IF NOT EXISTS document_processing_jobs (
    id UUID PRIMARY KEY,
    document_id UUID NOT NULL REFERENCES project_documents(id) ON DELETE CASCADE,
    status VARCHAR(50) NOT NULL,
    attempt_count INTEGER NOT NULL DEFAULT 1,
    duration_ms BIGINT,
    error_message TEXT,
    processing_logs_json JSONB,
    started_at TIMESTAMPTZ,
    completed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_doc_jobs_doc_id ON document_processing_jobs(document_id);

CREATE TABLE IF NOT EXISTS document_extractions (
    id UUID PRIMARY KEY,
    document_id UUID NOT NULL REFERENCES project_documents(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    model_id VARCHAR(255),
    raw_json JSONB,
    missing_information_json JSONB,
    contradictions_json JSONB,
    overall_confidence DOUBLE PRECISION,
    review_status VARCHAR(50) NOT NULL DEFAULT 'PENDING_REVIEW',
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS ix_doc_extractions_doc_id ON document_extractions(document_id);

CREATE TABLE IF NOT EXISTS extracted_project_information (
    id UUID PRIMARY KEY,
    document_id UUID NOT NULL REFERENCES project_documents(id) ON DELETE CASCADE,
    extraction_id UUID NOT NULL REFERENCES document_extractions(id) ON DELETE CASCADE,
    project_name VARCHAR(512),
    project_ref_number VARCHAR(255),
    project_type VARCHAR(255),
    description TEXT,
    developer VARCHAR(255),
    tender_holder VARCHAR(255),
    contractor VARCHAR(255),
    executing_agency VARCHAR(255),
    regulatory_authority VARCHAR(255),
    ec_number VARCHAR(255),
    clearance_category VARCHAR(100),
    country VARCHAR(100),
    state VARCHAR(150),
    district VARCHAR(150),
    subdistrict VARCHAR(150),
    village VARCHAR(150),
    block VARCHAR(150),
    survey_number VARCHAR(255),
    plot_number VARCHAR(255),
    forest_compartment VARCHAR(255),
    location_description TEXT,
    project_area DOUBLE PRECISION,
    project_area_unit VARCHAR(50),
    commencement_date VARCHAR(100),
    completion_date VARCHAR(100),
    approval_date VARCHAR(100),
    vegetation_json JSONB,
    tree_felling_json JSONB,
    compensatory_plantation_json JSONB,
    survival_requirements_json JSONB,
    deadlines_json JSONB,
    regulatory_references_json JSONB,
    review_status VARCHAR(50) NOT NULL DEFAULT 'PENDING_REVIEW',
    approved_by UUID REFERENCES users(id) ON DELETE SET NULL,
    approved_at TIMESTAMPTZ,
    updated_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS ix_extracted_proj_doc_id ON extracted_project_information(document_id);

CREATE TABLE IF NOT EXISTS extracted_coordinates (
    id UUID PRIMARY KEY,
    document_id UUID NOT NULL REFERENCES project_documents(id) ON DELETE CASCADE,
    extraction_id UUID REFERENCES document_extractions(id) ON DELETE CASCADE,
    raw_coordinate_text TEXT,
    latitude DOUBLE PRECISION,
    longitude DOUBLE PRECISION,
    easting DOUBLE PRECISION,
    northing DOUBLE PRECISION,
    source_crs VARCHAR(100),
    datum VARCHAR(100),
    coordinate_format VARCHAR(100),
    classification VARCHAR(100) NOT NULL DEFAULT 'UNKNOWN',
    source_page INTEGER,
    source_text TEXT,
    validation_warnings_json JSONB,
    normalized_point geometry(Point, 4326),
    review_status VARCHAR(50) NOT NULL DEFAULT 'PENDING_REVIEW',
    approved_by UUID REFERENCES users(id) ON DELETE SET NULL,
    approved_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS ix_extracted_coords_doc_id ON extracted_coordinates(document_id);
CREATE INDEX IF NOT EXISTS idx_extracted_coords_point ON extracted_coordinates USING GIST (normalized_point);

CREATE TABLE IF NOT EXISTS project_geometry_reviews (
    id UUID PRIMARY KEY,
    document_id UUID NOT NULL REFERENCES project_documents(id) ON DELETE CASCADE,
    project_id UUID REFERENCES projects(id) ON DELETE SET NULL,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    generated_geometry geometry(MultiPolygon, 4326),
    source_crs VARCHAR(100),
    validation_warnings_json JSONB,
    review_status VARCHAR(50) NOT NULL DEFAULT 'PENDING_REVIEW',
    reviewed_by UUID REFERENCES users(id) ON DELETE SET NULL,
    reviewed_at TIMESTAMPTZ,
    notes TEXT,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_geom_reviews_doc_id ON project_geometry_reviews(document_id);
CREATE INDEX IF NOT EXISTS idx_geom_reviews_geom ON project_geometry_reviews USING GIST (generated_geometry);

CREATE TABLE IF NOT EXISTS extracted_obligations (
    id UUID PRIMARY KEY,
    document_id UUID NOT NULL REFERENCES project_documents(id) ON DELETE CASCADE,
    extraction_id UUID NOT NULL REFERENCES document_extractions(id) ON DELETE CASCADE,
    project_id UUID REFERENCES projects(id) ON DELETE SET NULL,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    category VARCHAR(100) NOT NULL,
    description TEXT NOT NULL,
    required_action TEXT,
    target_quantity DOUBLE PRECISION,
    unit VARCHAR(50),
    deadline VARCHAR(100),
    verification_frequency VARCHAR(100),
    applicable_location TEXT,
    regulatory_reference VARCHAR(255),
    source_page INTEGER,
    source_text TEXT,
    confidence DOUBLE PRECISION,
    review_status VARCHAR(50) NOT NULL DEFAULT 'PENDING_REVIEW',
    promoted_obligation_id UUID REFERENCES environmental_obligations(id) ON DELETE SET NULL,
    reviewed_by UUID REFERENCES users(id) ON DELETE SET NULL,
    reviewed_at TIMESTAMPTZ,
    review_notes TEXT,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_extracted_obligations_doc_id ON extracted_obligations(document_id);
CREATE INDEX IF NOT EXISTS ix_extracted_obligations_org_id ON extracted_obligations(organization_id);

CREATE TABLE IF NOT EXISTS document_approval_history (
    id UUID PRIMARY KEY,
    document_id UUID NOT NULL REFERENCES project_documents(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    approval_scope VARCHAR(50) NOT NULL,
    entity_id VARCHAR(255),
    decision VARCHAR(50) NOT NULL,
    actor_id UUID REFERENCES users(id) ON DELETE SET NULL,
    notes TEXT,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_doc_approval_history_doc_id ON document_approval_history(document_id);
