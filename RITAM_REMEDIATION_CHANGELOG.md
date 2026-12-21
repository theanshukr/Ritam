# RITAM — Remediation Changelog

**Audit Date:** 2026-12-21  
**Scope:** Targeted remediation of `BP-01`–`BP-13` plus 24-step E2E audit test and 6 technical audit reports.

---

## 1. Modified Backend Files

| File | Defect IDs | Summary of Change |
|---|---|---|
| [SpatialBaselineService.java](file:///c:/Users/MANIK%20MEHRA/RITAM/backend-java/src/main/java/com/ritam/baseline/service/SpatialBaselineService.java) | `BP-01`, `BP-02`, `BP-05` | Added `getBaselineAuthorized(projectId, baselineId)` across detail/history/submit/approve/reject; enforced `pg == null \|\| !"APPROVED"` gate in `createBaseline`; rejected `baselinePeriodEnd > projectCommencementDate`; blocked mutating already `APPROVED` baselines in `submitForReview` and `approveBaseline`. |
| [GeometryEngineService.java](file:///c:/Users/MANIK%20MEHRA/RITAM/backend-java/src/main/java/com/ritam/geospatial/service/GeometryEngineService.java) | `BP-08`, `BP-10` | Hardened `parseKmlBytes` against XXE (`FEATURE_SECURE_PROCESSING`, `disallow-doctype-decl`, disabled external entities, `setExpandEntityReferences(false)`); bounded `parseKmzBytes` `.kml` decompression to `10 MB`; removed non-boundary coordinate fallback in `generateFromCoordinates`. |
| [DocumentService.java](file:///c:/Users/MANIK%20MEHRA/RITAM/backend-java/src/main/java/com/ritam/document/service/DocumentService.java) | `BP-03`, `BP-04` | Added `parseDeadlineSafely(String)` and `promoteObligation(doc, eo)` preserving deadlines; added `confirmDocumentForProject(projectId, documentId, payload)` linking unassigned doc/coords/obligations and promoting previously approved obligations; upserted `APPROVED` `ProjectGeometry` + `ProjectGeometryVersion` (`PHASE1_DOCUMENT_APPROVAL`) in `reviewOrApproveDocument` when `geojsonBoundary` is provided. |
| [DocumentController.java](file:///c:/Users/MANIK%20MEHRA/RITAM/backend-java/src/main/java/com/ritam/document/controller/DocumentController.java) | `BP-03` | Wired `POST /projects/{id}/documents/confirm` to call `documentService.confirmDocumentForProject(id, documentId, payload)`. |
| [ExtractedCoordinate.java](file:///c:/Users/MANIK%20MEHRA/RITAM/backend-java/src/main/java/com/ritam/document/entity/ExtractedCoordinate.java) | `BP-13` | Added `@JsonIgnore` on JTS `Point normalizedPoint` to prevent Jackson infinite recursion (`nesting depth 1001`) on raw entity endpoints. |
| [ObligationRiskAssessmentRepository.java](file:///c:/Users/MANIK%20MEHRA/RITAM/backend-java/src/main/java/com/ritam/risk/repository/ObligationRiskAssessmentRepository.java) | `BP-06` | Added `void deleteByRiskAssessmentId(UUID riskAssessmentId);`. |
| [ObligationEvidenceLinkRepository.java](file:///c:/Users/MANIK%20MEHRA/RITAM/backend-java/src/main/java/com/ritam/risk/repository/ObligationEvidenceLinkRepository.java) | `BP-06` | Added `void deleteByRiskAssessmentId(UUID riskAssessmentId);`. |
| [ObligationFulfilmentMetricRepository.java](file:///c:/Users/MANIK%20MEHRA/RITAM/backend-java/src/main/java/com/ritam/risk/repository/ObligationFulfilmentMetricRepository.java) | `BP-06` | Added `void deleteByRiskAssessmentId(UUID riskAssessmentId);`. |
| [EnvironmentalRiskFactorRepository.java](file:///c:/Users/MANIK%20MEHRA/RITAM/backend-java/src/main/java/com/ritam/risk/repository/EnvironmentalRiskFactorRepository.java) | `BP-06` | Added `void deleteByRiskAssessmentId(UUID riskAssessmentId);`. |
| [EnvironmentalRiskRecommendationRepository.java](file:///c:/Users/MANIK%20MEHRA/RITAM/backend-java/src/main/java/com/ritam/risk/repository/EnvironmentalRiskRecommendationRepository.java) | `BP-06` | Added `void deleteByRiskAssessmentId(UUID riskAssessmentId);`. |
| [RiskIntelligenceService.java](file:///c:/Users/MANIK%20MEHRA/RITAM/backend-java/src/main/java/com/ritam/risk/service/RiskIntelligenceService.java) | `BP-06`, `BP-07` | Deleted all 5 child collections + `flush()` before recalculating; injected `com.ritam.field.repository.EvidenceObligationLinkRepository` and scoped verified evidence per obligation. |
| [CommunicationService.java](file:///c:/Users/MANIK%20MEHRA/RITAM/backend-java/src/main/java/com/ritam/communication/service/CommunicationService.java) | `BP-11` | Added `TERMINAL_OR_DISPATCHED` state guard in `submit`, `approve`, and `dispatch`; changed `IN_APP` delivery log status from `"DELIVERED"` to `"DISPATCHED_IN_APP"`. |

---

## 2. Modified Frontend Files

| File | Defect IDs | Summary of Change |
|---|---|---|
| [DigitalTwinView.jsx](file:///c:/Users/MANIK%20MEHRA/RITAM/frontend/src/components/DigitalTwinView.jsx) | `BP-12`, `BP-09` | Added `dateFrom`/`dateTo` `<input type="date">` filters and Clear Dates button on Lifecycle Graph toolbar (hides `NOT_AVAILABLE` nodes while date filter active); removed unused `ShieldCheck` import. |
| [ComplianceDecisionView.jsx](file:///c:/Users/MANIK%20MEHRA/RITAM/frontend/src/components/ComplianceDecisionView.jsx) | `BP-09` | Added assessment selector `<select>` wiring previously unused `assessments` state. |
| [FieldEvidenceVaultView.jsx](file:///c:/Users/MANIK%20MEHRA/RITAM/frontend/src/components/FieldEvidenceVaultView.jsx) | `BP-09` | Removed unused `ShieldCheck` import. |
| [RiskIntelligenceView.jsx](file:///c:/Users/MANIK%20MEHRA/RITAM/frontend/src/components/RiskIntelligenceView.jsx) | `BP-09` | Rendered `Top Risk Factors` list using previously unused `factors` state. |

---

## 3. New Files Added

| File | Purpose |
|---|---|
| [CompletePhases1To10PipelineAuditTest.java](file:///c:/Users/MANIK%20MEHRA/RITAM/backend-java/src/test/java/com/ritam/pipeline/CompletePhases1To10PipelineAuditTest.java) | 24-step E2E audit test verifying Phases 1–10, real PDFBox & `LocalFileStorageService`, `BP-01`–`BP-08`, `BP-10`, `BP-11`, `BP-13`, RBAC, tenant isolation, PDF magic bytes, and honest `NOT_AVAILABLE` tender track. |
| [RITAM_COMPLETE_SYSTEM_AUDIT_REPORT.md](file:///c:/Users/MANIK%20MEHRA/RITAM/RITAM_COMPLETE_SYSTEM_AUDIT_REPORT.md) | 15-section full-system audit report. |
| [RITAM_PIPELINE_INTEGRATION_MATRIX.md](file:///c:/Users/MANIK%20MEHRA/RITAM/RITAM_PIPELINE_INTEGRATION_MATRIX.md) | Phase-to-phase producer/consumer matrix & gates. |
| [RITAM_BROKEN_POINTS_REGISTER.md](file:///c:/Users/MANIK%20MEHRA/RITAM/RITAM_BROKEN_POINTS_REGISTER.md) | Complete register of `BP-01`–`BP-13` and `INFRA-01`–`INFRA-03`/`SCI-01`. |
| [RITAM_CODE_QUALITY_REVIEW.md](file:///c:/Users/MANIK%20MEHRA/RITAM/RITAM_CODE_QUALITY_REVIEW.md) | Code quality, security, AI separation, and lint review. |
| [RITAM_END_TO_END_TEST_REPORT.md](file:///c:/Users/MANIK%20MEHRA/RITAM/RITAM_END_TO_END_TEST_REPORT.md) | Exact test commands, 24-step breakdown, and prior live GPU evidence. |
| [RITAM_REMEDIATION_CHANGELOG.md](file:///c:/Users/MANIK%20MEHRA/RITAM/RITAM_REMEDIATION_CHANGELOG.md) | This changelog. |

---

## 4. Protected Files Confirmed Untouched
- Flyway migrations `V1__baseline_schema.sql` through `V11__phase10_environmental_digital_twin.sql`.
- Teammate-owned map files: `SpatialMap.jsx`, `SpatialMap2D.jsx`, `SpatialMap3D.jsx`, `MapLayerConfig.js`, `MapTilerProvider.js`.
- Git history, remotes, repository visibility, collaborators, and secrets.
