-- V11: Phase 10 Environmental Digital Twin & Lifecycle Graph

CREATE TABLE IF NOT EXISTS lifecycle_events (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    tender_id VARCHAR(120),
    lifecycle_track VARCHAR(30) NOT NULL,
    lifecycle_type VARCHAR(40) NOT NULL,
    event_type VARCHAR(80) NOT NULL,
    event_title VARCHAR(255) NOT NULL,
    event_description TEXT,
    source_phase VARCHAR(30) NOT NULL,
    source_entity_type VARCHAR(80),
    source_entity_id VARCHAR(120),
    source_version VARCHAR(40),
    occurred_at TIMESTAMPTZ,
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    approved_at TIMESTAMPTZ,
    status VARCHAR(40) NOT NULL DEFAULT 'PENDING',
    department_id UUID REFERENCES departments(id) ON DELETE SET NULL,
    responsible_user_id UUID REFERENCES users(id) ON DELETE SET NULL,
    evidence_reference VARCHAR(255),
    depends_on_event_id UUID,
    superseded_by_event_id UUID,
    metadata_json JSONB,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS ix_le_project_id ON lifecycle_events(project_id);
CREATE INDEX IF NOT EXISTS ix_le_track_occurred ON lifecycle_events(project_id, lifecycle_track, occurred_at);

CREATE TABLE IF NOT EXISTS digital_twin_snapshots (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    snapshot_label VARCHAR(120) NOT NULL,
    overall_compliance_status VARCHAR(50),
    overall_risk_score DOUBLE PRECISION,
    latest_ndvi_mean DOUBLE PRECISION,
    ndvi_delta_mean DOUBLE PRECISION,
    total_obligations INTEGER NOT NULL DEFAULT 0,
    compliant_obligations INTEGER NOT NULL DEFAULT 0,
    open_risk_alerts INTEGER NOT NULL DEFAULT 0,
    verified_evidence_count INTEGER NOT NULL DEFAULT 0,
    methodology_version VARCHAR(40) NOT NULL DEFAULT 'v1.0',
    snapshot_json JSONB,
    created_by UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_dts_project_id ON digital_twin_snapshots(project_id);
