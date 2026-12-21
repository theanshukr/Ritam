# RITAM — Phase 7: Field Verification & Evidence Vault

Phase 7 connects Phase 5 satellite change detections and Phase 6 risk alerts to ground-level field verification, SHA-256 & PostGIS evidence validation, Apache-2.0 computer vision analysis, and an authority-reviewed Evidence Vault.

## Implemented Components
- **Database Migration:** `backend-java/src/main/resources/db/migration/V8__phase7_field_verification_and_evidence_vault.sql` (`field_inspections`, `evidence_validation_results`, `vision_analysis_jobs`, `vision_detections`, `vision_segmentation_results`, `evidence_obligation_links`, `evidence_verification_history`).
- **Backend:** `FieldVerificationController`, `FieldVerificationService`, `VisionServiceClient`.
- **Storage:** Reuses `ObjectStorageService` (`LocalFileStorageService`, `STORAGE_PROVIDER=local`). Original evidence files are never overwritten; annotated vision outputs are stored separately under `tenants/{orgId}/projects/{projectId}/vision-annotated/{evidenceId}.png`.
- **Frontend:** `FieldEvidenceVaultView.jsx` integrated into `EditorialNav.jsx` and `App.jsx`.
