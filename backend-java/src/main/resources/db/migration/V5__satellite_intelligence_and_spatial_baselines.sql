-- V5: Phase 3 Spatial Baseline Engine & Phase 4 Satellite Intelligence

CREATE TABLE IF NOT EXISTS satellite_observations (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    scene_id VARCHAR(255) NOT NULL,
    mission VARCHAR(50) NOT NULL,
    provider_name VARCHAR(100) NOT NULL,
    acquisition_date TIMESTAMPTZ,
    processing_level VARCHAR(50),
    cloud_cover_pct DOUBLE PRECISION,
    polarization VARCHAR(50),
    spatial_resolution_m DOUBLE PRECISION,
    available_bands_json JSONB,
    footprint geometry(Geometry, 4326),
    access_url TEXT,
    availability_status VARCHAR(50) NOT NULL DEFAULT 'DISCOVERED',
    metadata_json JSONB,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    UNIQUE (project_id, scene_id, mission)
);
CREATE INDEX IF NOT EXISTS ix_sat_obs_project_id ON satellite_observations(project_id);
CREATE INDEX IF NOT EXISTS idx_sat_obs_footprint ON satellite_observations USING GIST (footprint);

CREATE TABLE IF NOT EXISTS satellite_acquisition_jobs (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    observation_id UUID NOT NULL REFERENCES satellite_observations(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    scene_id VARCHAR(255) NOT NULL,
    mission VARCHAR(50) NOT NULL,
    status VARCHAR(50) NOT NULL,
    attempt_count INTEGER NOT NULL DEFAULT 1,
    progress_pct INTEGER NOT NULL DEFAULT 0,
    error_message TEXT,
    started_at TIMESTAMPTZ,
    completed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_sat_acq_jobs_project_id ON satellite_acquisition_jobs(project_id);

CREATE TABLE IF NOT EXISTS satellite_raster_assets (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    observation_id UUID REFERENCES satellite_observations(id) ON DELETE SET NULL,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    asset_type VARCHAR(50) NOT NULL,
    object_key VARCHAR(512) NOT NULL,
    storage_url TEXT NOT NULL,
    file_hash_sha256 VARCHAR(128) NOT NULL,
    file_size_bytes BIGINT NOT NULL,
    crs VARCHAR(100) DEFAULT 'EPSG:4326',
    resolution_m DOUBLE PRECISION,
    nodata_value DOUBLE PRECISION,
    quality_score DOUBLE PRECISION,
    processing_params_json JSONB,
    statistics_json JSONB,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_sat_assets_project_id ON satellite_raster_assets(project_id);

CREATE TABLE IF NOT EXISTS spatial_baselines (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    approved_geometry_id UUID REFERENCES project_geometries(id) ON DELETE RESTRICT,
    approved_geometry_version_id UUID REFERENCES project_geometry_versions(id) ON DELETE RESTRICT,
    baseline_period_start DATE NOT NULL,
    baseline_period_end DATE NOT NULL,
    ec_approval_date DATE,
    project_commencement_date DATE,
    status VARCHAR(50) NOT NULL DEFAULT 'DRAFT',
    current_version_id UUID,
    quality_flag VARCHAR(50) NOT NULL DEFAULT 'SUFFICIENT',
    created_by UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS ix_spatial_baselines_project_id ON spatial_baselines(project_id);

CREATE TABLE IF NOT EXISTS spatial_baseline_versions (
    id UUID PRIMARY KEY,
    spatial_baseline_id UUID NOT NULL REFERENCES spatial_baselines(id) ON DELETE CASCADE,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    version_number INTEGER NOT NULL,
    previous_version_id UUID,
    observation_count INTEGER NOT NULL DEFAULT 0,
    avg_cloud_cover_pct DOUBLE PRECISION,
    spatial_resolution_m DOUBLE PRECISION,
    crs VARCHAR(100) DEFAULT 'EPSG:4326',
    ndvi_mean DOUBLE PRECISION,
    ndvi_min DOUBLE PRECISION,
    ndvi_max DOUBLE PRECISION,
    vegetation_coverage_pct DOUBLE PRECISION,
    vegetation_density_json JSONB,
    land_cover_json JSONB,
    water_coverage_pct DOUBLE PRECISION,
    terrain_stats_json JSONB,
    formulas_json JSONB,
    processing_params_json JSONB,
    source_observation_ids_json JSONB,
    quality_notes TEXT,
    created_by UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_sb_versions_baseline_id ON spatial_baseline_versions(spatial_baseline_id, version_number);

CREATE TABLE IF NOT EXISTS spatial_baseline_approvals (
    id UUID PRIMARY KEY,
    spatial_baseline_id UUID NOT NULL REFERENCES spatial_baselines(id) ON DELETE CASCADE,
    version_id UUID NOT NULL REFERENCES spatial_baseline_versions(id) ON DELETE CASCADE,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    decision VARCHAR(50) NOT NULL,
    reviewer_id UUID REFERENCES users(id) ON DELETE SET NULL,
    reviewed_at TIMESTAMPTZ,
    rejection_reason TEXT,
    notes TEXT,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_sb_approvals_baseline_id ON spatial_baseline_approvals(spatial_baseline_id);
