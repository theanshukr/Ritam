-- V4: Phase 2 Project Geospatial Intelligence Engine

ALTER TABLE extracted_coordinates ADD COLUMN IF NOT EXISTS project_id UUID REFERENCES projects(id) ON DELETE CASCADE;
ALTER TABLE extracted_coordinates ADD COLUMN IF NOT EXISTS utm_zone INTEGER;
ALTER TABLE extracted_coordinates ADD COLUMN IF NOT EXISTS utm_hemisphere VARCHAR(2);
CREATE INDEX IF NOT EXISTS ix_extracted_coords_project_id ON extracted_coordinates(project_id);

CREATE TABLE IF NOT EXISTS project_geometries (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    geometry_type VARCHAR(50) NOT NULL,
    status VARCHAR(50) NOT NULL DEFAULT 'CANDIDATE',
    current_version_id UUID,
    approved_geometry geometry(Geometry, 4326),
    source_crs VARCHAR(100),
    area_hectares DOUBLE PRECISION,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS ix_project_geometries_project_id ON project_geometries(project_id);
CREATE INDEX IF NOT EXISTS idx_project_geometries_geom ON project_geometries USING GIST (approved_geometry);

CREATE TABLE IF NOT EXISTS project_geometry_versions (
    id UUID PRIMARY KEY,
    project_geometry_id UUID NOT NULL REFERENCES project_geometries(id) ON DELETE CASCADE,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    version_number INTEGER NOT NULL,
    previous_version_id UUID,
    geometry_data geometry(Geometry, 4326),
    source_crs VARCHAR(100),
    area_hectares DOUBLE PRECISION,
    source_type VARCHAR(100) NOT NULL,
    validation_status VARCHAR(50) NOT NULL DEFAULT 'VALID',
    validation_warnings_json JSONB,
    correction_suggestions_json JSONB,
    created_by UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_proj_geom_versions_geom_id ON project_geometry_versions(project_geometry_id, version_number);

CREATE TABLE IF NOT EXISTS project_geometry_sources (
    id UUID PRIMARY KEY,
    project_geometry_id UUID NOT NULL REFERENCES project_geometries(id) ON DELETE CASCADE,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    document_id UUID REFERENCES project_documents(id) ON DELETE SET NULL,
    source_type VARCHAR(100) NOT NULL,
    source_filename VARCHAR(512),
    object_key VARCHAR(512),
    file_hash_sha256 VARCHAR(128),
    original_crs VARCHAR(100),
    metadata_json JSONB,
    created_at TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS geospatial_reviews (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    project_geometry_id UUID NOT NULL REFERENCES project_geometries(id) ON DELETE CASCADE,
    version_id UUID NOT NULL REFERENCES project_geometry_versions(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    status VARCHAR(50) NOT NULL DEFAULT 'DRAFT',
    reviewer_id UUID REFERENCES users(id) ON DELETE SET NULL,
    reviewed_at TIMESTAMPTZ,
    rejection_reason TEXT,
    notes TEXT,
    validation_summary_json JSONB,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_geospatial_reviews_project_id ON geospatial_reviews(project_id);

CREATE TABLE IF NOT EXISTS geospatial_import_jobs (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    uploaded_by UUID REFERENCES users(id) ON DELETE SET NULL,
    import_format VARCHAR(50) NOT NULL,
    original_filename VARCHAR(512) NOT NULL,
    object_key VARCHAR(512),
    file_hash_sha256 VARCHAR(128),
    status VARCHAR(50) NOT NULL,
    feature_count INTEGER DEFAULT 0,
    error_messages_json JSONB,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
