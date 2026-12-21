-- V15: NoData-aware valid comparison footprints and image co-registration metadata

ALTER TABLE tree_verification_datasets
    ADD COLUMN IF NOT EXISTS valid_footprint geometry(Geometry, 4326),
    ADD COLUMN IF NOT EXISTS excluded_nodata_footprint geometry(Geometry, 4326),
    ADD COLUMN IF NOT EXISTS valid_coverage_pct DOUBLE PRECISION;

CREATE INDEX IF NOT EXISTS idx_tvd_valid_footprint
    ON tree_verification_datasets USING GIST (valid_footprint);

CREATE TABLE IF NOT EXISTS tree_comparison_assessments (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    historical_run_id UUID NOT NULL REFERENCES tree_detection_runs(id) ON DELETE CASCADE,
    current_run_id UUID NOT NULL REFERENCES tree_detection_runs(id) ON DELETE CASCADE,
    comparison_status VARCHAR(60) NOT NULL,
    valid_coverage_pct DOUBLE PRECISION,
    valid_comparison_area_sqm DOUBLE PRECISION,
    excluded_area_sqm DOUBLE PRECISION,
    valid_comparison_footprint geometry(Geometry, 4326),
    registration_method VARCHAR(80),
    registration_status VARCHAR(60),
    control_point_count INTEGER,
    inlier_count INTEGER,
    residual_error_m DOUBLE PRECISION,
    registration_confidence DOUBLE PRECISION,
    estimated_transform_json JSONB,
    created_by UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS ix_tca_cmp_project ON tree_comparison_assessments(project_id);
CREATE INDEX IF NOT EXISTS idx_tca_cmp_valid_fp ON tree_comparison_assessments USING GIST (valid_comparison_footprint);
