# RITAM — Code Quality Review

**Audit Date:** 2026-12-21  
**Codebase Metrics:** `266` main Java files, `14` test Java files, `75` JPA repositories, `24` REST controllers, `11` Flyway migrations (`V1`–`V11`), `3` Python microservices, React 19 + Vite 8.2.2 frontend.

---

## 1. Backend Architecture & Separation of Concerns
- **Strengths:** Clean modular package-by-feature layout (`auth`, `project`, `document`, `geospatial`, `baseline`, `satellite`, `change`, `risk`, `field`, `evidence`, `compliance`, `reports`, `communication`, `digitaltwin`, `storage`, `security`, `audit`). Business logic lives in `@Service` classes; controllers remain thin routing/validation layers.
- **Transaction Boundaries:** Services consistently declare `@Transactional` on mutating workflows and `@Transactional(readOnly = true)` on read paths. Adding `riskAssessmentRepository.flush()` after bulk `deleteByRiskAssessmentId(...)` calls (`BP-06`) prevents stale persistence-context state during recalculation.
- **Prerequisite & Lifecycle State Enforcement:** Phase gates are now consistently enforced server-side (`BP-01`, `BP-02`, `BP-04`, `BP-05`, `BP-10`, `BP-11`).

## 2. DTO vs Raw Entity Serialization Hygiene
- **Key Finding (`BP-13`):** Returning raw JPA entities carrying JTS `org.locationtech.jts.geom.*` fields caused Jackson infinite recursion (`envelope` -> `envelope` -> depth `1001`) on `POST /api/v1/projects/{id}/geospatial/coordinates`. Fixed immediately with `@JsonIgnore` on `ExtractedCoordinate.normalizedPoint`.
- **Remaining Technical Debt:** Several endpoints in `DocumentController`, `SpatialBaselineController`, `CommunicationController`, and `CentralizedReportController` still return raw JPA entities rather than dedicated DTO records (unlike `EvidenceController`, `EnvironmentalChangeController`, `RiskIntelligenceController`, and `ComplianceDecisionController`, which already use DTOs). Recommend standardizing on Java `record` DTOs across all controllers in a future cleanup sprint.
- **Compiler Note:** `EnvironmentalChangeService.java` produces an unchecked-operations compiler note (`-Xlint:unchecked`). Recommend replacing raw `Map`/`List` casts with typed `TypeReference` helpers.

## 3. Deterministic Computation vs AI Separation
- **Exemplary Separation:** Zero LLM calls are used for mathematical calculations. NDVI, delta statistics, area in hectares, fulfilment percentages, survival rates, deadline windows, and weighted multi-dimensional risk scores are computed deterministically in Java/Python.
- **Graceful Degradation:** When `Qwen/Qwen3-VL-2B-Instruct` (`:8093`) is unreachable, `QwenIntelligenceClient` cleanly degrades to `FALLBACK_DETERMINISTIC` interpretations with explicit status tagging rather than crashing workflows or fabricating AI provenance.

## 4. Input Hardening & Security Hygiene
- **XML / KMZ Hardening (`BP-08`):** `GeometryEngineService.parseKmlBytes` now sets `XMLConstants.FEATURE_SECURE_PROCESSING`, `disallow-doctype-decl`, disabled external general/parameter entities, and `setExpandEntityReferences(false)`. `parseKmzBytes` enforces a `10 MB` uncompressed cap per `.kml` entry to block zip-bomb DoS attacks.
- **Storage Safety:** `LocalFileStorageService` prevents path traversal (`..`, null bytes, normalized root check), rejects empty uploads and duplicate keys, and returns logical `local://ritam/` URIs without exposing host paths.
- **Authorization:** Tenant isolation (`TenantContext.assertOrganizationAccess`) and role checks (`@PreAuthorize("hasAnyRole('ADMIN', 'AUTHORITY')")`) are enforced across all sensitive mutations.

## 5. Python Microservices & License Compliance
- **Environment Isolation:** Dedicated virtual environments exist for `ai/ritam-raster-service/.venv` (`rasterio 1.5.2`) and `ai/ritam-vision-service/.venv` (PyTorch `2.7.1+cu118`, CUDA enabled).
- **Commercial License Compliance:** Zero AGPL-3.0 `ultralytics` dependency. Computer vision strictly uses Apache-2.0 `PekingU/rtdetr_r50vd` and Apache-2.0 `facebook/sam2.1-hiera-tiny`. Model caches remain gitignored.
- **Minor Observation:** `ai/ritam-doc-ai` currently relies on the vision virtualenv when running its unit tests (`..\ritam-vision-service\.venv\Scripts\python.exe`). Consider keeping an explicit doc-AI venv note in developer docs if running independently.

## 6. Frontend Code Quality & Lint Findings
- **Build Health:** `vite build` succeeds cleanly in `988 ms` (`2,178` modules).
- **Bundle Size Note:** Main chunk is `1,955.85 kB` (`512.93 kB` gzipped). Vite recommends code-splitting routes/views via dynamic `import()` for faster initial load.
- **Lint (`oxlint` on Phase 5–10 views):** `0` errors, `19` remaining warnings after removing unused `ShieldCheck` imports and wiring `assessments` + `factors` (`BP-09`). Remaining warnings are pre-existing React Compiler hints (`preserve-manual-memoization` for `selectedProject?.id` dependencies and `set-state-in-effect` for async data loading in `useEffect`).
- **Teammate File (`INFRA-03`):** `frontend/src/services/map/MapTilerProvider.js` fails `oxlint` due to non-UTF-8 encoding; intentionally untouched per ownership boundary.

## 7. Prioritized Follow-Up Improvements
1. **High:** Convert remaining raw-entity controller responses (`DocumentController`, `SpatialBaselineController`, `CommunicationController`, `CentralizedReportController`) to explicit Java `record` DTOs.
2. **Medium:** Re-save `MapTilerProvider.js` as UTF-8 (coordinate with map teammate).
3. **Medium:** Add dynamic `import()` route-level code splitting in `frontend/src/App.jsx`.
4. **Low:** Clean up unchecked cast warnings in `EnvironmentalChangeService.java` and React Compiler `useCallback`/`useEffect` warnings in Phase 5–10 views.
