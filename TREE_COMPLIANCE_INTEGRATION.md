# RITAM — Tree Compliance Integration

## 1. Deterministic Compliance Rules (`ComplianceDecisionService.java`)
- **Scenario A (Tree Preservation):** Potential loss clusters from Detectree2 (`POTENTIAL_TREE_LOSS_CLUSTER` in `PENDING_REVIEW` / `FIELD_VERIFICATION_REQUIRED`) prevent automatic `COMPLIANT` rulings and hold status at `PENDING_VERIFICATION` until field/authority verification completes.
- **Scenario B (Plantation Obligation):** Potential new-growth detections never automatically fulfill `COMPENSATORY_AFFORESTATION` / `TREE_PLANTATION` targets without verified `MitigationAction` quantities and authority-verified evidence.
- **Scenario C (Insufficient / Incomparable Imagery):** Datasets marked `UNSUPPORTED_RESOLUTION` (e.g., Sentinel-2 `10 m`) are rejected from Detectree2 crown detection (`400`) and annotated as ineligible for crown-level verification.
- **Scenario D (Confirmed Loss):** Authority review setting `CONFIRMED_LOSS` transitions `VEGETATION_CONSERVATION` / `LAND_RESTORATION` obligations to `NON_COMPLIANT`.

## 2. Centralized Reporting (`CentralizedReportingService.java`)
`COMPLETE_PROJECT` and `TREE_VERIFICATION` reports record `detectree2_datasets_total`, `detectree2_latest_crown_count`, `detectree2_anomalies_pending`, and full source IDs in `sources_json` and `summary_payload_json`.

## 3. Frontend Integration (`TreeVerificationView.jsx`)
Added under `Tree Verification` tab (`App.jsx`, `EditorialNav.jsx`, `client.js`) without touching teammate-owned map components (`SpatialMap*.jsx`, `MapLayerConfig.js`, `MapTilerProvider.js`).
