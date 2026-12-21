-- V14: Detectree2 Tree Crown Detection, Temporal Comparison, Spatial Anomalies & Human Review

CREATE TABLE IF NOT EXISTS tree_verification_datasets (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    dataset_type VARCHAR(40) NOT NULL, -- HISTORICAL_BASELINE, POST_COMPLETION
    capture_date DATE NOT NULL,
    source_provider VARCHAR(120) NOT NULL,
    original_filename VARCHAR(255) NOT NULL,
    image_storage_key VARCHAR(512) NOT NULL,
    image_storage_url TEXT NOT NULL,
    image_checksum_sha256 VARCHAR(128) NOT NULL,
    image_gsd_m DOUBLE PRECISION,
    crs VARCHAR(80),
    geotransform_json JSONB,
    imagery_quality_status VARCHAR(60) NOT NULL DEFAULT 'PENDING_VALIDATION',
    routing_target VARCHAR(80),
    processing_status VARCHAR(60) NOT NULL DEFAULT 'UPLOADED',
    footprint geometry(Geometry, 4326),
    created_by UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_tvd_project_type ON tree_verification_datasets(project_id, dataset_type);
CREATE INDEX IF NOT EXISTS idx_tvd_footprint ON tree_verification_datasets USING GIST (footprint);

CREATE TABLE IF NOT EXISTS tree_detection_runs (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    dataset_id UUID NOT NULL REFERENCES tree_verification_datasets(id) ON DELETE CASCADE,
    model_name VARCHAR(150) NOT NULL,
    model_version VARCHAR(100) NOT NULL,
    inference_config_json JSONB,
    detection_count INTEGER NOT NULL DEFAULT 0,
    total_crown_area_sqm DOUBLE PRECISION DEFAULT 0.0,
    average_crown_area_sqm DOUBLE PRECISION DEFAULT 0.0,
    median_crown_area_sqm DOUBLE PRECISION DEFAULT 0.0,
    rejected_detections INTEGER NOT NULL DEFAULT 0,
    processing_duration_ms BIGINT DEFAULT 0,
    run_status VARCHAR(60) NOT NULL DEFAULT 'COMPLETED',
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_tdr_dataset ON tree_detection_runs(dataset_id);

CREATE TABLE IF NOT EXISTS tree_crown_detections (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    dataset_id UUID NOT NULL REFERENCES tree_verification_datasets(id) ON DELETE CASCADE,
    detection_run_id UUID NOT NULL REFERENCES tree_detection_runs(id) ON DELETE CASCADE,
    label VARCHAR(80) NOT NULL DEFAULT 'detected_tree_crown',
    detection_confidence DOUBLE PRECISION NOT NULL,
    crown_area_sqm DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    centroid geometry(Point, 4326),
    crown_geometry geometry(Geometry, 4326),
    mask_storage_key VARCHAR(512),
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_tcd_run ON tree_crown_detections(detection_run_id);
CREATE INDEX IF NOT EXISTS idx_tcd_centroid ON tree_crown_detections USING GIST (centroid);
CREATE INDEX IF NOT EXISTS idx_tcd_crown_geom ON tree_crown_detections USING GIST (crown_geometry);

CREATE TABLE IF NOT EXISTS tree_crown_temporal_matches (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    historical_run_id UUID NOT NULL REFERENCES tree_detection_runs(id) ON DELETE CASCADE,
    current_run_id UUID NOT NULL REFERENCES tree_detection_runs(id) ON DELETE CASCADE,
    historical_detection_id UUID REFERENCES tree_crown_detections(id) ON DELETE SET NULL,
    current_detection_id UUID REFERENCES tree_crown_detections(id) ON DELETE SET NULL,
    matching_score DOUBLE PRECISION,
    centroid_distance_m DOUBLE PRECISION,
    overlap_score DOUBLE PRECISION,
    temporal_status VARCHAR(60) NOT NULL,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_tctm_project ON tree_crown_temporal_matches(project_id);

CREATE TABLE IF NOT EXISTS tree_change_anomalies (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    historical_run_id UUID REFERENCES tree_detection_runs(id) ON DELETE SET NULL,
    current_run_id UUID REFERENCES tree_detection_runs(id) ON DELETE SET NULL,
    anomaly_type VARCHAR(80) NOT NULL,
    severity VARCHAR(30) NOT NULL,
    confidence DOUBLE PRECISION NOT NULL DEFAULT 0.5,
    affected_count INTEGER NOT NULL DEFAULT 0,
    change_geometry geometry(Geometry, 4326),
    historical_evidence_ref TEXT,
    current_evidence_ref TEXT,
    verification_status VARCHAR(50) NOT NULL DEFAULT 'PENDING_REVIEW',
    related_obligation_id UUID REFERENCES environmental_obligations(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_tca_project ON tree_change_anomalies(project_id);
CREATE INDEX IF NOT EXISTS idx_tca_geom ON tree_change_anomalies USING GIST (change_geometry);

CREATE TABLE IF NOT EXISTS tree_verification_reviews (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    anomaly_id UUID NOT NULL REFERENCES tree_change_anomalies(id) ON DELETE CASCADE,
    reviewer_id UUID REFERENCES users(id) ON DELETE SET NULL,
    review_status VARCHAR(50) NOT NULL,
    previous_status VARCHAR(50),
    new_status VARCHAR(50) NOT NULL,
    comments TEXT,
    evidence_reference TEXT,
    reviewed_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_tvr_anomaly ON tree_verification_reviews(anomaly_id);
