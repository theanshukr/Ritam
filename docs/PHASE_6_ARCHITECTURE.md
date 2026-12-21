# RITAM — Phase 6 Architecture

```
React (RiskIntelligenceView.jsx)
  │  REST + JWT
  ▼
Spring Boot (RiskIntelligenceController -> RiskIntelligenceService)
  ├── Reads Phase 1 EnvironmentalObligations & MitigationActions
  ├── Reads Phase 2-3 Approved Geometry & Baseline context
  ├── Reads Phase 5 EnvironmentalChangeAssessments, Metrics & Zones
  ├── Reads EvidenceRecord (VERIFIED) from Evidence Vault
  ├── Computes deterministic fulfilment, schedule risk & weighted risk score
  ├── Persists 10 Flyway V7 tables (scoring_configs, risk_assessments,
  │   obligation_risk_assessments, evidence_links, fulfilment_metrics,
  │   risk_factors, risk_alerts, recommendations, ai_interpretations, review_history)
  └── Calls Qwen3-VL-2B (:8093 POST /interpret-risk) with deterministic fallback
```
