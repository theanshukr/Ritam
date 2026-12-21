# RITAM — Phase 8: Compliance Decision Engine

Phase 8 aggregates approved obligations (Phase 1), approved geometry (Phase 2), approved baselines (Phase 3), satellite observations (Phase 4), change detection (Phase 5), risk intelligence (Phase 6), and verified field evidence (Phase 7) into deterministic, obligation-wise compliance rulings.

## Implemented Components
- **Database Migration:** `backend-java/src/main/resources/db/migration/V9__phase8_compliance_decision_engine.sql` (`compliance_rule_versions`, `compliance_assessments`, `compliance_obligation_results`, `compliance_evidence_links`, `corrective_actions`, `compliance_decision_history`).
- **Backend:** `ComplianceDecisionController`, `ComplianceDecisionService`.
- **Scientific & Legal Safeguards:**
  - Missing evidence never produces `NON_COMPLIANT` (`INSUFFICIENT_EVIDENCE` or `PENDING_VERIFICATION`).
  - Unverified evidence cannot satisfy an obligation.
  - Bidirectional Phase 8 -> Phase 7 feedback: `ADDITIONAL_EVIDENCE_REQUIRED` can automatically dispatch Phase 7 `FieldInspection` tasks for evidence gaps.
  - Downloadable Apache PDFBox compliance report (`GET .../report.pdf`).
- **Frontend:** `ComplianceDecisionView.jsx` integrated into `EditorialNav.jsx` and `App.jsx`.
