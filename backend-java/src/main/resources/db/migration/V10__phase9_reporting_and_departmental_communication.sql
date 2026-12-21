-- V10: Phase 9 Centralized Reporting & Departmental Communication

CREATE TABLE IF NOT EXISTS report_templates (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    name VARCHAR(150) NOT NULL,
    department_branding VARCHAR(255),
    header_title VARCHAR(255),
    footer_text TEXT,
    required_sections_json JSONB,
    applicable_report_types_json JSONB,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_by UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS ix_rt_org_id ON report_templates(organization_id);

CREATE TABLE IF NOT EXISTS environmental_reports (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    template_id UUID REFERENCES report_templates(id) ON DELETE SET NULL,
    report_type VARCHAR(80) NOT NULL,
    title VARCHAR(255) NOT NULL,
    version_number INTEGER NOT NULL DEFAULT 1,
    previous_version_id UUID,
    review_status VARCHAR(40) NOT NULL DEFAULT 'DRAFT',
    is_archived BOOLEAN NOT NULL DEFAULT FALSE,
    source_references_json JSONB,
    report_payload_json JSONB,
    ai_summary TEXT,
    storage_object_key VARCHAR(512),
    file_hash_sha256 VARCHAR(128),
    generated_by UUID REFERENCES users(id) ON DELETE SET NULL,
    reviewed_by UUID REFERENCES users(id) ON DELETE SET NULL,
    reviewed_at TIMESTAMPTZ,
    review_comments TEXT,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS ix_er_project_id ON environmental_reports(project_id);
CREATE INDEX IF NOT EXISTS ix_er_org_id ON environmental_reports(organization_id);

CREATE TABLE IF NOT EXISTS report_generation_history (
    id UUID PRIMARY KEY,
    report_id UUID NOT NULL REFERENCES environmental_reports(id) ON DELETE CASCADE,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    action VARCHAR(50) NOT NULL,
    previous_status VARCHAR(40),
    new_status VARCHAR(40) NOT NULL,
    actor_id UUID REFERENCES users(id) ON DELETE SET NULL,
    comments TEXT,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_rgh_report_id ON report_generation_history(report_id);

CREATE TABLE IF NOT EXISTS departments (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    name VARCHAR(200) NOT NULL,
    department_code VARCHAR(60) NOT NULL,
    category VARCHAR(80) NOT NULL,
    official_email VARCHAR(200),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    UNIQUE (organization_id, department_code)
);
CREATE INDEX IF NOT EXISTS ix_dept_org_id ON departments(organization_id);

CREATE TABLE IF NOT EXISTS department_officers (
    id UUID PRIMARY KEY,
    department_id UUID NOT NULL REFERENCES departments(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    full_name VARCHAR(200) NOT NULL,
    designation VARCHAR(150) NOT NULL,
    official_email VARCHAR(200) NOT NULL,
    can_approve BOOLEAN NOT NULL DEFAULT FALSE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_do_dept_id ON department_officers(department_id);

CREATE TABLE IF NOT EXISTS departmental_communications (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    department_id UUID NOT NULL REFERENCES departments(id) ON DELETE RESTRICT,
    recipient_officer_id UUID REFERENCES department_officers(id) ON DELETE SET NULL,
    attached_report_id UUID REFERENCES environmental_reports(id) ON DELETE SET NULL,
    reference_number VARCHAR(100) NOT NULL UNIQUE,
    letter_type VARCHAR(80) NOT NULL,
    channel VARCHAR(40) NOT NULL DEFAULT 'IN_APP_AND_LETTER',
    subject VARCHAR(255) NOT NULL,
    message_body TEXT NOT NULL,
    supporting_evidence_refs_json JSONB,
    statutory_notice_flag BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(40) NOT NULL DEFAULT 'DRAFT',
    created_by UUID REFERENCES users(id) ON DELETE SET NULL,
    approved_by UUID REFERENCES users(id) ON DELETE SET NULL,
    approved_at TIMESTAMPTZ,
    dispatched_at TIMESTAMPTZ,
    acknowledged_by UUID REFERENCES users(id) ON DELETE SET NULL,
    acknowledged_at TIMESTAMPTZ,
    response_text TEXT,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS ix_dc_project_id ON departmental_communications(project_id);

CREATE TABLE IF NOT EXISTS communication_delivery_logs (
    id UUID PRIMARY KEY,
    communication_id UUID NOT NULL REFERENCES departmental_communications(id) ON DELETE CASCADE,
    channel VARCHAR(40) NOT NULL,
    delivery_status VARCHAR(40) NOT NULL,
    provider_message TEXT,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_cdl_comm_id ON communication_delivery_logs(communication_id);

CREATE TABLE IF NOT EXISTS notification_events (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    category VARCHAR(80) NOT NULL,
    title VARCHAR(255) NOT NULL,
    message TEXT NOT NULL,
    source_entity_type VARCHAR(80),
    source_entity_id VARCHAR(120),
    dedup_key VARCHAR(255) NOT NULL,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_ne_project_id ON notification_events(project_id);
CREATE INDEX IF NOT EXISTS ix_ne_dedup ON notification_events(project_id, dedup_key);
