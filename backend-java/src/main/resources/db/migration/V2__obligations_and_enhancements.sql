-- V2: Environmental Obligations, Refresh Tokens, Field/Tree/Evidence/Audit Enhancements

-- Refresh Tokens for JWT session lifecycle
CREATE TABLE IF NOT EXISTS refresh_tokens (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash VARCHAR(128) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_refresh_tokens_user_id ON refresh_tokens(user_id);

-- Baselines enhancements (historical observation metadata, NDVI stats, source imagery, responsible user)
ALTER TABLE baselines ADD COLUMN IF NOT EXISTS observation_date DATE;
ALTER TABLE baselines ADD COLUMN IF NOT EXISTS ndvi_mean DOUBLE PRECISION;
ALTER TABLE baselines ADD COLUMN IF NOT EXISTS ndvi_min DOUBLE PRECISION;
ALTER TABLE baselines ADD COLUMN IF NOT EXISTS ndvi_max DOUBLE PRECISION;
ALTER TABLE baselines ADD COLUMN IF NOT EXISTS source_imagery_ref VARCHAR(255);
ALTER TABLE baselines ADD COLUMN IF NOT EXISTS metadata_json JSONB;
ALTER TABLE baselines ADD COLUMN IF NOT EXISTS responsible_user_id UUID REFERENCES users(id) ON DELETE SET NULL;

-- Environmental Obligations (Core RITAM module)
CREATE TABLE IF NOT EXISTS environmental_obligations (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    organization_id UUID REFERENCES organizations(id) ON DELETE RESTRICT,
    category VARCHAR(100) NOT NULL,
    description TEXT NOT NULL,
    required_target DOUBLE PRECISION NOT NULL DEFAULT 0,
    target_unit VARCHAR(50) DEFAULT 'TREES',
    applicable_area geometry(MultiPolygon, 4326),
    deadline TIMESTAMPTZ,
    verification_frequency_days INTEGER DEFAULT 90,
    compliance_criteria_json JSONB,
    status VARCHAR(50) NOT NULL DEFAULT 'PENDING',
    supporting_documents JSONB,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS ix_obligations_project_id ON environmental_obligations(project_id);
CREATE INDEX IF NOT EXISTS ix_obligations_org_id ON environmental_obligations(organization_id);
CREATE INDEX IF NOT EXISTS idx_obligations_area ON environmental_obligations USING GIST (applicable_area);

-- Monitoring enhancements
ALTER TABLE change_events ADD COLUMN IF NOT EXISTS baseline_date_from DATE;
ALTER TABLE change_events ADD COLUMN IF NOT EXISTS baseline_date_to DATE;
ALTER TABLE change_events ADD COLUMN IF NOT EXISTS current_date_from DATE;
ALTER TABLE change_events ADD COLUMN IF NOT EXISTS current_date_to DATE;
ALTER TABLE change_events ADD COLUMN IF NOT EXISTS ndvi_delta DOUBLE PRECISION;
ALTER TABLE change_events ADD COLUMN IF NOT EXISTS reviewed_by UUID REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE change_events ADD COLUMN IF NOT EXISTS reviewed_at TIMESTAMPTZ;

-- Mitigation Action enhancements (link to obligation, change event, and responsible officer)
ALTER TABLE mitigation_actions ADD COLUMN IF NOT EXISTS obligation_id UUID REFERENCES environmental_obligations(id) ON DELETE SET NULL;
ALTER TABLE mitigation_actions ADD COLUMN IF NOT EXISTS change_event_id UUID REFERENCES change_events(id) ON DELETE SET NULL;
ALTER TABLE mitigation_actions ADD COLUMN IF NOT EXISTS responsible_officer_id UUID REFERENCES users(id) ON DELETE SET NULL;

-- Tree Identity & Field Verification enhancements
ALTER TABLE tree_identities ADD COLUMN IF NOT EXISTS tree_tag VARCHAR(100) UNIQUE;
ALTER TABLE tree_identities ADD COLUMN IF NOT EXISTS project_id UUID REFERENCES projects(id) ON DELETE CASCADE;
ALTER TABLE tree_identities ADD COLUMN IF NOT EXISTS plantation_date DATE;
ALTER TABLE tree_identities ADD COLUMN IF NOT EXISTS photo_url TEXT;
ALTER TABLE tree_identities ADD COLUMN IF NOT EXISTS verification_status VARCHAR(50) DEFAULT 'PENDING';
ALTER TABLE tree_identities ADD COLUMN IF NOT EXISTS health_observations TEXT;
ALTER TABLE tree_identities ADD COLUMN IF NOT EXISTS survival_status VARCHAR(50) DEFAULT 'ALIVE';

CREATE TABLE IF NOT EXISTS tree_verification_history (
    id UUID PRIMARY KEY,
    tree_id UUID NOT NULL REFERENCES tree_identities(id) ON DELETE CASCADE,
    verified_by UUID REFERENCES users(id) ON DELETE SET NULL,
    verification_status VARCHAR(50) NOT NULL,
    survival_status VARCHAR(50),
    health_observations TEXT,
    evidence_record_id UUID,
    verified_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_tree_verif_tree_id ON tree_verification_history(tree_id);

-- Evidence Record enhancements (MinIO object key, size, content type, associations, verification workflow)
ALTER TABLE evidence_records ADD COLUMN IF NOT EXISTS project_id UUID REFERENCES projects(id) ON DELETE CASCADE;
ALTER TABLE evidence_records ADD COLUMN IF NOT EXISTS obligation_id UUID REFERENCES environmental_obligations(id) ON DELETE SET NULL;
ALTER TABLE evidence_records ADD COLUMN IF NOT EXISTS organization_id UUID REFERENCES organizations(id) ON DELETE RESTRICT;
ALTER TABLE evidence_records ADD COLUMN IF NOT EXISTS object_key VARCHAR(512);
ALTER TABLE evidence_records ADD COLUMN IF NOT EXISTS file_name VARCHAR(255);
ALTER TABLE evidence_records ADD COLUMN IF NOT EXISTS content_type VARCHAR(100);
ALTER TABLE evidence_records ADD COLUMN IF NOT EXISTS file_size_bytes BIGINT;
ALTER TABLE evidence_records ADD COLUMN IF NOT EXISTS classification VARCHAR(100);
ALTER TABLE evidence_records ADD COLUMN IF NOT EXISTS verification_status VARCHAR(50) NOT NULL DEFAULT 'UPLOADED';
ALTER TABLE evidence_records ADD COLUMN IF NOT EXISTS verified_by UUID REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE evidence_records ADD COLUMN IF NOT EXISTS verified_at TIMESTAMPTZ;
ALTER TABLE evidence_records ADD COLUMN IF NOT EXISTS verification_notes TEXT;

-- Audit Logs enhancements (organization + tamper-evident hash chain)
ALTER TABLE audit_logs ADD COLUMN IF NOT EXISTS organization_id UUID REFERENCES organizations(id) ON DELETE SET NULL;
ALTER TABLE audit_logs ADD COLUMN IF NOT EXISTS prev_hash VARCHAR(64);
ALTER TABLE audit_logs ADD COLUMN IF NOT EXISTS record_hash VARCHAR(64);
CREATE INDEX IF NOT EXISTS ix_audit_logs_org_id ON audit_logs(organization_id);
CREATE INDEX IF NOT EXISTS ix_audit_logs_entity ON audit_logs(entity_type, entity_id);
