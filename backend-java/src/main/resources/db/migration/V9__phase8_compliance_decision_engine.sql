-- V9: Phase 8 Compliance Decision Engine

CREATE TABLE IF NOT EXISTS compliance_rule_versions (
    id UUID PRIMARY KEY,
    version_label VARCHAR(50) NOT NULL UNIQUE,
    default_plantation_threshold_pct DOUBLE PRECISION NOT NULL DEFAULT 100.0,
    default_survival_threshold_pct DOUBLE PRECISION NOT NULL DEFAULT 75.0,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS compliance_assessments (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    rule_version_id UUID NOT NULL REFERENCES compliance_rule_versions(id) ON DELETE RESTRICT,
    overall_status VARCHAR(50) NOT NULL DEFAULT 'PENDING_VERIFICATION',
    decision_status VARCHAR(50) NOT NULL DEFAULT 'GENERATED',
    total_obligations INTEGER NOT NULL DEFAULT 0,
    compliant_count INTEGER NOT NULL DEFAULT 0,
    partially_compliant_count INTEGER NOT NULL DEFAULT 0,
    non_compliant_count INTEGER NOT NULL DEFAULT 0,
    pending_verification_count INTEGER NOT NULL DEFAULT 0,
    insufficient_evidence_count INTEGER NOT NULL DEFAULT 0,
    overdue_count INTEGER NOT NULL DEFAULT 0,
    not_assessable_count INTEGER NOT NULL DEFAULT 0,
    created_by UUID REFERENCES users(id) ON DELETE SET NULL,
    reviewed_by UUID REFERENCES users(id) ON DELETE SET NULL,
    reviewed_at TIMESTAMPTZ,
    authority_comments TEXT,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS ix_ca_project_id ON compliance_assessments(project_id);

CREATE TABLE IF NOT EXISTS compliance_obligation_results (
    id UUID PRIMARY KEY,
    compliance_assessment_id UUID NOT NULL REFERENCES compliance_assessments(id) ON DELETE CASCADE,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    obligation_id UUID NOT NULL REFERENCES environmental_obligations(id) ON DELETE CASCADE,
    rule_type VARCHAR(80) NOT NULL,
    required_target DOUBLE PRECISION,
    target_unit VARCHAR(50),
    verified_achievement DOUBLE PRECISION,
    calculated_pct DOUBLE PRECISION,
    calculation_method VARCHAR(255),
    compliance_status VARCHAR(50) NOT NULL,
    evidence_sufficiency VARCHAR(50) NOT NULL,
    risk_category VARCHAR(30),
    deadline TIMESTAMPTZ,
    explanation TEXT,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_cor_assessment_id ON compliance_obligation_results(compliance_assessment_id);

CREATE TABLE IF NOT EXISTS compliance_evidence_links (
    id UUID PRIMARY KEY,
    compliance_assessment_id UUID NOT NULL REFERENCES compliance_assessments(id) ON DELETE CASCADE,
    obligation_id UUID NOT NULL REFERENCES environmental_obligations(id) ON DELETE CASCADE,
    evidence_source_phase VARCHAR(40) NOT NULL,
    evidence_type VARCHAR(80) NOT NULL,
    reference_id VARCHAR(120) NOT NULL,
    verification_status VARCHAR(50) NOT NULL,
    provenance_note TEXT,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_cel_assessment_id ON compliance_evidence_links(compliance_assessment_id);

CREATE TABLE IF NOT EXISTS corrective_actions (
    id UUID PRIMARY KEY,
    compliance_assessment_id UUID NOT NULL REFERENCES compliance_assessments(id) ON DELETE CASCADE,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    obligation_id UUID REFERENCES environmental_obligations(id) ON DELETE SET NULL,
    title VARCHAR(255) NOT NULL,
    description TEXT NOT NULL,
    assigned_to UUID REFERENCES users(id) ON DELETE SET NULL,
    due_date TIMESTAMPTZ,
    status VARCHAR(40) NOT NULL DEFAULT 'OPEN',
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS ix_corr_project_id ON corrective_actions(project_id);

CREATE TABLE IF NOT EXISTS compliance_decision_history (
    id UUID PRIMARY KEY,
    compliance_assessment_id UUID NOT NULL REFERENCES compliance_assessments(id) ON DELETE CASCADE,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    action VARCHAR(60) NOT NULL,
    previous_decision_status VARCHAR(50),
    new_decision_status VARCHAR(50) NOT NULL,
    reviewer_id UUID REFERENCES users(id) ON DELETE SET NULL,
    comments TEXT,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_cdh_assessment_id ON compliance_decision_history(compliance_assessment_id);
