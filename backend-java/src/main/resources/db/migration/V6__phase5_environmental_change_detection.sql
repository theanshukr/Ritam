-- V6: Phase 5 Environmental Change Detection Engine

CREATE TABLE IF NOT EXISTS environmental_change_assessments (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    baseline_id UUID NOT NULL REFERENCES spatial_baselines(id) ON DELETE RESTRICT,
    baseline_version_id UUID NOT NULL REFERENCES spatial_baseline_versions(id) ON DELETE RESTRICT,
    approved_geometry_id UUID NOT NULL REFERENCES project_geometries(id) ON DELETE RESTRICT,
    approved_geometry_version_id UUID NOT NULL REFERENCES project_geometry_versions(id) ON DELETE RESTRICT,
    title VARCHAR(255) NOT NULL,
    comparison_mode VARCHAR(50) NOT NULL DEFAULT 'BASELINE_VS_CURRENT',
    period_start DATE NOT NULL,
    period_end DATE NOT NULL,
    decline_threshold DOUBLE PRECISION NOT NULL DEFAULT -0.15,
    gain_threshold DOUBLE PRECISION NOT NULL DEFAULT 0.15,
    status VARCHAR(50) NOT NULL DEFAULT 'CREATED',
    evidence_quality VARCHAR(50) NOT NULL DEFAULT 'INSUFFICIENT_DATA',
    review_status VARCHAR(50) NOT NULL DEFAULT 'PENDING_REVIEW',
    methodology_notes TEXT,
    error_message TEXT,
    created_by UUID REFERENCES users(id) ON DELETE SET NULL,
    reviewed_by UUID REFERENCES users(id) ON DELETE SET NULL,
    reviewed_at TIMESTAMPTZ,
    started_at TIMESTAMPTZ,
    completed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS ix_eca_project_id ON environmental_change_assessments(project_id);
CREATE INDEX IF NOT EXISTS ix_eca_org_id ON environmental_change_assessments(organization_id);

CREATE TABLE IF NOT EXISTS environmental_change_observations (
    id UUID PRIMARY KEY,
    assessment_id UUID NOT NULL REFERENCES environmental_change_assessments(id) ON DELETE CASCADE,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    satellite_observation_id UUID REFERENCES satellite_observations(id) ON DELETE SET NULL,
    observation_role VARCHAR(50) NOT NULL,
    mission VARCHAR(50) NOT NULL,
    scene_id VARCHAR(255) NOT NULL,
    acquisition_date TIMESTAMPTZ,
    cloud_cover_pct DOUBLE PRECISION,
    valid_pixel_pct DOUBLE PRECISION,
    spatial_resolution_m DOUBLE PRECISION,
    crs VARCHAR(100) DEFAULT 'EPSG:4326',
    metadata_json JSONB,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_eco_assessment_id ON environmental_change_observations(assessment_id);

CREATE TABLE IF NOT EXISTS environmental_change_metrics (
    id UUID PRIMARY KEY,
    assessment_id UUID NOT NULL REFERENCES environmental_change_assessments(id) ON DELETE CASCADE,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    baseline_ndvi_mean DOUBLE PRECISION,
    baseline_ndvi_median DOUBLE PRECISION,
    baseline_ndvi_min DOUBLE PRECISION,
    baseline_ndvi_max DOUBLE PRECISION,
    baseline_ndvi_std DOUBLE PRECISION,
    current_ndvi_mean DOUBLE PRECISION,
    current_ndvi_median DOUBLE PRECISION,
    current_ndvi_min DOUBLE PRECISION,
    current_ndvi_max DOUBLE PRECISION,
    current_ndvi_std DOUBLE PRECISION,
    ndvi_delta_mean DOUBLE PRECISION,
    ndvi_delta_median DOUBLE PRECISION,
    valid_pixel_count INTEGER NOT NULL DEFAULT 0,
    total_pixel_count INTEGER NOT NULL DEFAULT 0,
    valid_coverage_pct DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    decline_pct DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    gain_pct DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    stable_pct DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    estimated_decline_area_ha DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    estimated_gain_area_ha DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    estimated_stable_area_ha DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    water_metrics_json JSONB,
    land_cover_transitions_json JSONB,
    sar_indicators_json JSONB,
    formula VARCHAR(255),
    processing_version VARCHAR(50) DEFAULT '1.0',
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_ecm_assessment_id ON environmental_change_metrics(assessment_id);

CREATE TABLE IF NOT EXISTS environmental_change_zones (
    id UUID PRIMARY KEY,
    assessment_id UUID NOT NULL REFERENCES environmental_change_assessments(id) ON DELETE CASCADE,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    zone_type VARCHAR(80) NOT NULL,
    scientific_classification VARCHAR(100) NOT NULL DEFAULT 'OBSERVED_VEGETATION_DECLINE',
    severity VARCHAR(50) NOT NULL,
    mean_ndvi_delta DOUBLE PRECISION,
    estimated_area_ha DOUBLE PRECISION,
    is_persistent BOOLEAN NOT NULL DEFAULT FALSE,
    geometry geometry(Geometry, 4326),
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_ecz_assessment_id ON environmental_change_zones(assessment_id);
CREATE INDEX IF NOT EXISTS idx_ecz_geometry ON environmental_change_zones USING GIST (geometry);

CREATE TABLE IF NOT EXISTS environmental_change_raster_assets (
    id UUID PRIMARY KEY,
    assessment_id UUID NOT NULL REFERENCES environmental_change_assessments(id) ON DELETE CASCADE,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    asset_type VARCHAR(80) NOT NULL,
    object_key VARCHAR(512) NOT NULL,
    storage_url TEXT NOT NULL,
    file_hash_sha256 VARCHAR(128) NOT NULL,
    file_size_bytes BIGINT NOT NULL,
    crs VARCHAR(100) DEFAULT 'EPSG:4326',
    processing_params_json JSONB,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_ecra_assessment_id ON environmental_change_raster_assets(assessment_id);

CREATE TABLE IF NOT EXISTS environmental_change_comparisons (
    id UUID PRIMARY KEY,
    assessment_id UUID NOT NULL REFERENCES environmental_change_assessments(id) ON DELETE CASCADE,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    period_label VARCHAR(100) NOT NULL,
    window_start DATE NOT NULL,
    window_end DATE NOT NULL,
    ndvi_mean DOUBLE PRECISION,
    ndvi_delta_vs_baseline DOUBLE PRECISION,
    decline_pct DOUBLE PRECISION,
    gain_pct DOUBLE PRECISION,
    cloud_cover_pct DOUBLE PRECISION,
    evidence_quality VARCHAR(50),
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_ecc_assessment_id ON environmental_change_comparisons(assessment_id);

CREATE TABLE IF NOT EXISTS environmental_change_ai_interpretations (
    id UUID PRIMARY KEY,
    assessment_id UUID NOT NULL REFERENCES environmental_change_assessments(id) ON DELETE CASCADE,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    model_id VARCHAR(150) NOT NULL,
    prompt_version VARCHAR(50) NOT NULL,
    ai_status VARCHAR(50) NOT NULL,
    summary TEXT,
    vegetation_decline_explanation TEXT,
    implications TEXT,
    structured_output_json JSONB,
    evidence_gaps_json JSONB,
    recommended_checks_json JSONB,
    generation_ms BIGINT,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_ecai_assessment_id ON environmental_change_ai_interpretations(assessment_id);

CREATE TABLE IF NOT EXISTS environmental_change_evidence (
    id UUID PRIMARY KEY,
    assessment_id UUID NOT NULL REFERENCES environmental_change_assessments(id) ON DELETE CASCADE,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    evidence_record_id UUID REFERENCES evidence_records(id) ON DELETE SET NULL,
    evidence_type VARCHAR(80) NOT NULL,
    reference_key VARCHAR(255) NOT NULL,
    verification_status VARCHAR(50) NOT NULL DEFAULT 'UNVERIFIED',
    notes TEXT,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_ece_assessment_id ON environmental_change_evidence(assessment_id);

CREATE TABLE IF NOT EXISTS environmental_change_review_history (
    id UUID PRIMARY KEY,
    assessment_id UUID NOT NULL REFERENCES environmental_change_assessments(id) ON DELETE CASCADE,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    action VARCHAR(50) NOT NULL,
    previous_status VARCHAR(50),
    new_status VARCHAR(50) NOT NULL,
    reviewer_id UUID REFERENCES users(id) ON DELETE SET NULL,
    comments TEXT,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_ecrh_assessment_id ON environmental_change_review_history(assessment_id);
