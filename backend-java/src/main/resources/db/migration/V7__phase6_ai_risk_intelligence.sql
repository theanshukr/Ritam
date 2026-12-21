-- V7: Phase 6 AI Risk Intelligence Engine

CREATE TABLE IF NOT EXISTS risk_scoring_configurations (
    id UUID PRIMARY KEY,
    version_label VARCHAR(50) NOT NULL UNIQUE,
    fulfilment_gap_weight DOUBLE PRECISION NOT NULL DEFAULT 0.25,
    deadline_risk_weight DOUBLE PRECISION NOT NULL DEFAULT 0.20,
    environmental_change_weight DOUBLE PRECISION NOT NULL DEFAULT 0.20,
    evidence_quality_weight DOUBLE PRECISION NOT NULL DEFAULT 0.15,
    historical_performance_weight DOUBLE PRECISION NOT NULL DEFAULT 0.10,
    unresolved_alerts_weight DOUBLE PRECISION NOT NULL DEFAULT 0.10,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS environmental_risk_assessments (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    scoring_config_id UUID NOT NULL REFERENCES risk_scoring_configurations(id) ON DELETE RESTRICT,
    change_assessment_id UUID REFERENCES environmental_change_assessments(id) ON DELETE SET NULL,
    overall_risk_score DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    risk_category VARCHAR(30) NOT NULL DEFAULT 'LOW',
    obligations_assessed INTEGER NOT NULL DEFAULT 0,
    critical_obligations INTEGER NOT NULL DEFAULT 0,
    high_risk_obligations INTEGER NOT NULL DEFAULT 0,
    overdue_obligations INTEGER NOT NULL DEFAULT 0,
    insufficient_evidence_obligations INTEGER NOT NULL DEFAULT 0,
    assessment_completeness_pct DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    unavailable_dimensions_json JSONB,
    status VARCHAR(50) NOT NULL DEFAULT 'DRAFT',
    review_status VARCHAR(50) NOT NULL DEFAULT 'PENDING_REVIEW',
    created_by UUID REFERENCES users(id) ON DELETE SET NULL,
    reviewed_by UUID REFERENCES users(id) ON DELETE SET NULL,
    reviewed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS ix_era_project_id ON environmental_risk_assessments(project_id);
CREATE INDEX IF NOT EXISTS ix_era_org_id ON environmental_risk_assessments(organization_id);

CREATE TABLE IF NOT EXISTS obligation_risk_assessments (
    id UUID PRIMARY KEY,
    risk_assessment_id UUID NOT NULL REFERENCES environmental_risk_assessments(id) ON DELETE CASCADE,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    obligation_id UUID NOT NULL REFERENCES environmental_obligations(id) ON DELETE CASCADE,
    normalized_type VARCHAR(80) NOT NULL,
    fulfilment_status VARCHAR(50) NOT NULL,
    fulfilment_pct DOUBLE PRECISION,
    survival_rate_pct DOUBLE PRECISION,
    remaining_days BIGINT,
    overdue_days BIGINT,
    risk_score DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    risk_category VARCHAR(30) NOT NULL DEFAULT 'LOW',
    evidence_sufficiency VARCHAR(50) NOT NULL DEFAULT 'INSUFFICIENT_EVIDENCE',
    dimension_scores_json JSONB,
    unavailable_dimensions_json JSONB,
    explanation TEXT,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_ora_risk_assessment_id ON obligation_risk_assessments(risk_assessment_id);
CREATE INDEX IF NOT EXISTS ix_ora_obligation_id ON obligation_risk_assessments(obligation_id);

CREATE TABLE IF NOT EXISTS obligation_evidence_links (
    id UUID PRIMARY KEY,
    risk_assessment_id UUID NOT NULL REFERENCES environmental_risk_assessments(id) ON DELETE CASCADE,
    obligation_id UUID NOT NULL REFERENCES environmental_obligations(id) ON DELETE CASCADE,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    evidence_id VARCHAR(120) NOT NULL,
    evidence_type VARCHAR(80) NOT NULL,
    source_system VARCHAR(80) NOT NULL,
    observation_date TIMESTAMPTZ,
    spatial_relevance VARCHAR(50) NOT NULL,
    temporal_relevance VARCHAR(50) NOT NULL,
    verification_status VARCHAR(50) NOT NULL,
    evidence_quality VARCHAR(50) NOT NULL,
    relationship_rationale TEXT,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_oel_risk_assessment_id ON obligation_evidence_links(risk_assessment_id);

CREATE TABLE IF NOT EXISTS obligation_fulfilment_metrics (
    id UUID PRIMARY KEY,
    risk_assessment_id UUID NOT NULL REFERENCES environmental_risk_assessments(id) ON DELETE CASCADE,
    obligation_id UUID NOT NULL REFERENCES environmental_obligations(id) ON DELETE CASCADE,
    target_quantity DOUBLE PRECISION,
    target_unit VARCHAR(50),
    verified_quantity DOUBLE PRECISION,
    surviving_quantity DOUBLE PRECISION,
    required_survival_pct DOUBLE PRECISION,
    measured_survival_pct DOUBLE PRECISION,
    fulfilment_pct DOUBLE PRECISION,
    calculation_formula TEXT,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_ofm_risk_assessment_id ON obligation_fulfilment_metrics(risk_assessment_id);

CREATE TABLE IF NOT EXISTS environmental_risk_factors (
    id UUID PRIMARY KEY,
    risk_assessment_id UUID NOT NULL REFERENCES environmental_risk_assessments(id) ON DELETE CASCADE,
    obligation_id UUID REFERENCES environmental_obligations(id) ON DELETE SET NULL,
    factor_code VARCHAR(80) NOT NULL,
    severity VARCHAR(30) NOT NULL,
    contribution_score DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    description TEXT NOT NULL,
    evidence_references_json JSONB,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_erf_risk_assessment_id ON environmental_risk_factors(risk_assessment_id);

CREATE TABLE IF NOT EXISTS environmental_risk_alerts (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    risk_assessment_id UUID REFERENCES environmental_risk_assessments(id) ON DELETE SET NULL,
    obligation_id UUID REFERENCES environmental_obligations(id) ON DELETE SET NULL,
    alert_category VARCHAR(80) NOT NULL,
    severity VARCHAR(30) NOT NULL,
    description TEXT NOT NULL,
    evidence_references_json JSONB,
    detection_date TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    risk_contribution DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    recommended_action TEXT,
    assigned_reviewer UUID REFERENCES users(id) ON DELETE SET NULL,
    status VARCHAR(40) NOT NULL DEFAULT 'OPEN',
    resolution_notes TEXT,
    dedup_key VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ DEFAULT NOW(),
    updated_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS ix_eralert_project_id ON environmental_risk_alerts(project_id);
CREATE INDEX IF NOT EXISTS ix_eralert_dedup ON environmental_risk_alerts(project_id, dedup_key, status);

CREATE TABLE IF NOT EXISTS environmental_risk_recommendations (
    id UUID PRIMARY KEY,
    risk_assessment_id UUID NOT NULL REFERENCES environmental_risk_assessments(id) ON DELETE CASCADE,
    obligation_id UUID REFERENCES environmental_obligations(id) ON DELETE SET NULL,
    action_type VARCHAR(80) NOT NULL,
    priority VARCHAR(30) NOT NULL,
    reason TEXT NOT NULL,
    source VARCHAR(40) NOT NULL DEFAULT 'DETERMINISTIC',
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_err_risk_assessment_id ON environmental_risk_recommendations(risk_assessment_id);

CREATE TABLE IF NOT EXISTS environmental_risk_ai_interpretations (
    id UUID PRIMARY KEY,
    risk_assessment_id UUID NOT NULL REFERENCES environmental_risk_assessments(id) ON DELETE CASCADE,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    model_id VARCHAR(150) NOT NULL,
    prompt_version VARCHAR(50) NOT NULL,
    ai_status VARCHAR(50) NOT NULL,
    risk_summary TEXT,
    structured_output_json JSONB,
    evidence_gaps_json JSONB,
    generation_ms BIGINT,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_erai_risk_assessment_id ON environmental_risk_ai_interpretations(risk_assessment_id);

CREATE TABLE IF NOT EXISTS environmental_risk_review_history (
    id UUID PRIMARY KEY,
    risk_assessment_id UUID NOT NULL REFERENCES environmental_risk_assessments(id) ON DELETE CASCADE,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    action VARCHAR(50) NOT NULL,
    previous_status VARCHAR(50),
    new_status VARCHAR(50) NOT NULL,
    reviewer_id UUID REFERENCES users(id) ON DELETE SET NULL,
    comments TEXT,
    created_at TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS ix_errh_risk_assessment_id ON environmental_risk_review_history(risk_assessment_id);
