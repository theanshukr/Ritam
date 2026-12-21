-- V13: Tree Detection, Crown Segmentation Polygons & T0/T1/T2 Temporal Verification Foundation

ALTER TABLE vision_analysis_jobs
    ADD COLUMN IF NOT EXISTS model_version VARCHAR(100),
    ADD COLUMN IF NOT EXISTS model_mode VARCHAR(60),
    ADD COLUMN IF NOT EXISTS input_mode VARCHAR(60),
    ADD COLUMN IF NOT EXISTS pipeline_status VARCHAR(60),
    ADD COLUMN IF NOT EXISTS tree_count INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS georeferencing_available BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS uncertainty_indicator VARCHAR(100),
    ADD COLUMN IF NOT EXISTS source_crs VARCHAR(80);

ALTER TABLE vision_detections
    ADD COLUMN IF NOT EXISTS detection_id_label VARCHAR(50),
    ADD COLUMN IF NOT EXISTS is_tree_class BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS tree_identity_id UUID REFERENCES tree_identities(id) ON DELETE SET NULL;

ALTER TABLE vision_segmentation_results
    ADD COLUMN IF NOT EXISTS segmentation_id_label VARCHAR(50),
    ADD COLUMN IF NOT EXISTS connected_components INTEGER,
    ADD COLUMN IF NOT EXISTS mask_quality VARCHAR(60),
    ADD COLUMN IF NOT EXISTS crown_polygon geometry(Geometry, 4326);

CREATE INDEX IF NOT EXISTS idx_vsr_crown_polygon ON vision_segmentation_results USING GIST (crown_polygon);

CREATE TABLE IF NOT EXISTS tree_observation_stages (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    evidence_record_id UUID REFERENCES evidence_records(id) ON DELETE SET NULL,
    vision_job_id UUID REFERENCES vision_analysis_jobs(id) ON DELETE SET NULL,
    observation_stage VARCHAR(40) NOT NULL, -- T0_BASELINE, T1_POST_PLANTATION, T2_SURVIVAL
    observation_date DATE NOT NULL,
    imagery_source VARCHAR(80) NOT NULL,
    spatial_resolution_m DOUBLE PRECISION,
    georeferenced BOOLEAN NOT NULL DEFAULT FALSE,
    detected_tree_count INTEGER NOT NULL DEFAULT 0,
    notes TEXT,
    created_by UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_tos_project_stage ON tree_observation_stages(project_id, observation_stage);

CREATE TABLE IF NOT EXISTS tree_temporal_matches (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    baseline_stage_id UUID REFERENCES tree_observation_stages(id) ON DELETE CASCADE,
    comparison_stage_id UUID NOT NULL REFERENCES tree_observation_stages(id) ON DELETE CASCADE,
    tree_identity_id UUID REFERENCES tree_identities(id) ON DELETE SET NULL,
    classification VARCHAR(60) NOT NULL, -- EXISTING_TREE, NEWLY_DETECTED_CANDIDATE, PREVIOUSLY_DETECTED_MISSING, POSSIBLE_DEAD_OR_REMOVED, UNCERTAIN_OBSERVATION
    spatial_distance_m DOUBLE PRECISION,
    crown_geometry geometry(Geometry, 4326),
    uncertainty_reason TEXT,
    verification_status VARCHAR(40) NOT NULL DEFAULT 'PENDING_REVIEW',
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_ttm_project_id ON tree_temporal_matches(project_id);
CREATE INDEX IF NOT EXISTS idx_ttm_crown_geometry ON tree_temporal_matches USING GIST (crown_geometry);
