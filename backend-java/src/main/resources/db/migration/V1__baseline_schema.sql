-- V1: Baseline Schema compatible with existing RITAM Alembic migrations (PostgreSQL + PostGIS)
CREATE EXTENSION IF NOT EXISTS postgis;
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

DO $$ BEGIN
    CREATE TYPE projectstatus AS ENUM ('DRAFT', 'BASELINE_PENDING', 'MONITORING_ACTIVE', 'UNDER_REVIEW', 'ACTION_REQUIRED', 'COMPLIANT', 'AT_RISK');
EXCEPTION WHEN duplicate_object THEN null;
END $$;

DO $$ BEGIN
    CREATE TYPE role AS ENUM ('AUTHORITY', 'DEVELOPER', 'FIELD_OFFICER', 'ADMIN');
EXCEPTION WHEN duplicate_object THEN null;
END $$;

DO $$ BEGIN
    CREATE TYPE actionstatus AS ENUM ('PLANNED', 'IN_PROGRESS', 'COMPLETED', 'VERIFIED', 'AT_RISK');
EXCEPTION WHEN duplicate_object THEN null;
END $$;

DO $$ BEGIN
    CREATE TYPE treestatus AS ENUM ('HEALTHY', 'AT_RISK', 'DEAD', 'MISSING');
EXCEPTION WHEN duplicate_object THEN null;
END $$;

CREATE TABLE IF NOT EXISTS organizations (
    id UUID PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    org_type VARCHAR(100),
    contact_email VARCHAR(255),
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS ix_organizations_name ON organizations(name);

CREATE TABLE IF NOT EXISTS users (
    id UUID PRIMARY KEY,
    email VARCHAR(255) NOT NULL UNIQUE,
    hashed_password VARCHAR(255) NOT NULL,
    full_name VARCHAR(255),
    role VARCHAR(50) DEFAULT 'DEVELOPER',
    is_active BOOLEAN DEFAULT TRUE,
    organization_id UUID REFERENCES organizations(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS ix_users_email ON users(email);

CREATE TABLE IF NOT EXISTS projects (
    id UUID PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    description TEXT,
    status VARCHAR(50) DEFAULT 'DRAFT',
    organization_id UUID REFERENCES organizations(id) ON DELETE RESTRICT,
    boundary geometry(MultiPolygon, 4326),
    area_hectares DOUBLE PRECISION,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS ix_projects_name ON projects(name);
CREATE INDEX IF NOT EXISTS idx_projects_boundary ON projects USING GIST (boundary);

CREATE TABLE IF NOT EXISTS baselines (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    estimated_trees INTEGER,
    green_cover_percentage DOUBLE PRECISION,
    vegetation_condition VARCHAR(100),
    sensitive_zones_count INTEGER,
    spatial_data geometry(MultiPolygon, 4326),
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS idx_baselines_spatial_data ON baselines USING GIST (spatial_data);

CREATE TABLE IF NOT EXISTS satellite_scenes (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    scene_id VARCHAR(255) NOT NULL,
    acquisition_date TIMESTAMPTZ,
    cloud_cover_pct DOUBLE PRECISION,
    source VARCHAR(100),
    provider VARCHAR(100),
    ndvi_mean DOUBLE PRECISION,
    ndvi_min DOUBLE PRECISION,
    ndvi_max DOUBLE PRECISION,
    image_url TEXT,
    metadata_json JSONB,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS ix_satellite_scenes_scene_id ON satellite_scenes(scene_id);

CREATE TABLE IF NOT EXISTS change_events (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    indicator VARCHAR(100),
    change_type VARCHAR(100),
    severity VARCHAR(50),
    confidence DOUBLE PRECISION,
    status VARCHAR(50),
    location geometry(Polygon, 4326),
    evidence_data JSONB,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS idx_change_events_location ON change_events USING GIST (location);

CREATE TABLE IF NOT EXISTS mitigation_actions (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    action_type VARCHAR(100),
    target_quantity INTEGER,
    completed_quantity INTEGER DEFAULT 0,
    verified_quantity INTEGER DEFAULT 0,
    surviving_quantity INTEGER DEFAULT 0,
    location geometry(Polygon, 4326),
    status VARCHAR(50) DEFAULT 'PLANNED',
    deadline TIMESTAMPTZ,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS idx_mitigation_actions_location ON mitigation_actions USING GIST (location);

CREATE TABLE IF NOT EXISTS tree_identities (
    id UUID PRIMARY KEY,
    mitigation_action_id UUID NOT NULL REFERENCES mitigation_actions(id) ON DELETE CASCADE,
    species VARCHAR(255),
    status VARCHAR(50) DEFAULT 'HEALTHY',
    location geometry(Point, 4326),
    last_verified TIMESTAMPTZ,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS idx_tree_identities_location ON tree_identities USING GIST (location);

CREATE TABLE IF NOT EXISTS evidence_records (
    id UUID PRIMARY KEY,
    entity_id VARCHAR(255),
    entity_type VARCHAR(100),
    evidence_type VARCHAR(100),
    url TEXT,
    file_hash_sha256 VARCHAR(128),
    metadata_json JSONB,
    location geometry(Point, 4326),
    uploaded_by UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS ix_evidence_records_entity_id ON evidence_records(entity_id);
CREATE INDEX IF NOT EXISTS ix_evidence_records_entity_type ON evidence_records(entity_type);
CREATE INDEX IF NOT EXISTS idx_evidence_records_location ON evidence_records USING GIST (location);

CREATE TABLE IF NOT EXISTS audit_logs (
    id UUID PRIMARY KEY,
    user_id UUID REFERENCES users(id) ON DELETE SET NULL,
    action VARCHAR(100) NOT NULL,
    entity_type VARCHAR(100) NOT NULL,
    entity_id VARCHAR(255) NOT NULL,
    changes JSONB,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ
);
