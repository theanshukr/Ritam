# RITAM — Phase 5 & 6 Pre-Implementation Audit

**Audit Date:** 2026-12-21  
**Scope:** Full repository inspection of Phases 1–4 before implementing Phase 5 (Environmental Change Detection) and Phase 6 (AI Risk Intelligence).

---

## 1. Reusable Components Identified

### 1.1 Backend (`backend-java` — Java 21 / Spring Boot 3 / Maven)
- **Authentication, RBAC & Multi-Tenancy:**
  - `JwtTokenProvider`, `JwtAuthenticationFilter`, `TenantContext`, `SecurityConfig` (`ADMIN`, `AUTHORITY`, `DEVELOPER`, `FIELD_OFFICER`).
  - `ProjectService.getProjectEntityAuthorized(UUID projectId)` enforces organization-level isolation.
- **Audit & Storage:**
  - `AuditService.record(...)` with tamper-evident hash chaining.
  - `ObjectStorageService` backed by `LocalFileStorageService` (`STORAGE_PROVIDER=local`, `./storage/ritam/`) with SHA-256 verification and path-traversal protection.
- **Phase 1 (Document & Obligation Intelligence):**
  - `ProjectDocument`, `DocumentPage`, `DocumentExtraction`, `ExtractedObligation` (preserves `sourcePage`, `sourceText`, `regulatoryReference`, `reviewStatus`).
  - `EnvironmentalObligation` (`category`, `description`, `requiredTarget`, `targetUnit`, `applicableArea`, `deadline`, `verificationFrequencyDays`, `complianceCriteriaJson`, `status`, `supportingDocuments`).
- **Phase 2 (Geospatial Intelligence):**
  - `ProjectGeometry` and `ProjectGeometryVersion` (`APPROVED` boundary geometry in PostGIS `EPSG:4326`, versioned).
- **Phase 3 (Spatial Baseline Engine):**
  - `SpatialBaseline` and `SpatialBaselineVersion` (stores `baselinePeriodStart`, `baselinePeriodEnd`, `ndviMean`, `ndviMin`, `ndviMax`, `vegetationCoveragePct`, `vegetationDensityJson`, `landCoverJson`, `waterCoveragePct`, `formulasJson`, `processingParamsJson`, `sourceObservationIdsJson`, approval status).
- **Phase 4 (Satellite Intelligence):**
  - `SatelliteObservation`, `SatelliteAcquisitionJob`, `SatelliteRasterAsset`, `Sentinel2Provider`, `Sentinel1Provider`, `SatelliteIntelligenceService`.
- **Existing Monitoring / Mitigation / Evidence / Tree:**
  - `ChangeEvent` (`change_events` table — basic alert entity), `MitigationAction`, `EvidenceRecord` (`UPLOADED`, `PENDING_REVIEW`, `VERIFIED`, `REJECTED`), `TreeIdentity`, `TreeVerificationHistory`.

### 1.2 AI Infrastructure (`ai/ritam-doc-ai`)
- **Model:** `Qwen/Qwen3-VL-2B-Instruct` loaded locally (`local_files_only=True`) via `RitamQwenDocumentEngine` in `ai/ritam-doc-ai/app/engine.py`.
- **Current Endpoint:** `POST /extract-document` (FastAPI on `:8093`).
- **Gap for Phase 5 & 6:** `ritam-doc-ai` currently only exposes `/extract-document`. We should extend `ritam-doc-ai` with `/interpret-change` and `/interpret-risk` endpoints reusing the exact same loaded `RitamQwenDocumentEngine` instance (no second model download, no duplicate service), with strict JSON parsing and deterministic fallback in Java if the AI service is offline or times out.

### 1.3 Raster Infrastructure (`ai/ritam-raster-service`)
- **Environment:** `ai/ritam-raster-service/.venv` with `rasterio 1.5.2`, `numpy`, `shapely`, `pyproj`, `fastapi`, `python-multipart`.
- **Current Endpoints:** `POST /process/ndvi`, `POST /process/geotiff`.
- **Gap for Phase 5:** Needs a dedicated `POST /process/change-detection` endpoint accepting baseline + current GeoTIFFs (or band arrays + optional green/SWIR for NDWI/NDBI), boundary GeoJSON, configurable decline/gain thresholds, cloud masking (SCL), NoData handling, valid-pixel coverage, NDVI delta stats, decline/improvement/stable area percentages, change-zone polygons (GeoJSON), and output change-detection GeoTIFF bytes/base64 for local storage persistence.

### 1.4 Frontend (`frontend` — React 19 + Vite 8)
- **Navigation & Shell:** `App.jsx` and `EditorialNav.jsx` with `apiClient` in `frontend/src/api/client.js`.
- **Map Ownership:** `SpatialMap.jsx`, `SpatialMap2D.jsx`, `SpatialMap3D.jsx`, `MapLayerConfig.js`, `MapTilerProvider.js` are owned by another team member and **must not be modified**.
- **Gap for Phase 5 & 6:** Add `EnvironmentalChangeDetectionView.jsx` and `RiskIntelligenceView.jsx`, wire them into `EditorialNav.jsx`, `App.jsx`, and `apiClient`.

---

## 2. Missing Functionality & Database Requirements

### 2.1 Phase 5 Database (`V6__phase5_environmental_change_detection.sql`)
- `environmental_change_assessments`
- `environmental_change_observations`
- `environmental_change_metrics`
- `environmental_change_zones` (PostGIS `geometry(Geometry, 4326)` + GIST index)
- `environmental_change_raster_assets`
- `environmental_change_comparisons`
- `environmental_change_ai_interpretations`
- `environmental_change_evidence`
- `environmental_change_review_history`

### 2.2 Phase 6 Database (`V7__phase6_ai_risk_intelligence.sql`)
- `risk_scoring_configurations` (versioned weights & thresholds)
- `environmental_risk_assessments`
- `obligation_risk_assessments`
- `obligation_evidence_links`
- `obligation_fulfilment_metrics`
- `environmental_risk_factors`
- `environmental_risk_alerts`
- `environmental_risk_recommendations`
- `environmental_risk_ai_interpretations`
- `environmental_risk_review_history`

---

## 3. Integration Risks & Mitigations
1. **Qwen3-VL-2B-Instruct Latency / Unavailability:** Java `QwenChangeAndRiskClient` will enforce timeouts and catch all exceptions, storing a structured fallback interpretation (`aiStatus = "FALLBACK_DETERMINISTIC"`) so deterministic raster/change/risk calculations always succeed.
2. **Copernicus CDSE `401 invalid_client`:** Live CDSE remains an external credential blocker; Phase 5 supports both Phase 4 `SatelliteObservation`/`SatelliteRasterAsset` records and uploaded/local GeoTIFF rasters, while never fabricating satellite scenes.
3. **H2GIS Test Compatibility vs. PostgreSQL/PostGIS:** Migrations `V6` and `V7` will use standard PostgreSQL + PostGIS DDL compatible with both live PostGIS and the H2GIS test profile (`spring.jpa.hibernate.ddl-auto: validate`), avoiding PostgreSQL-only syntax that breaks H2GIS Flyway execution in CI.
4. **Scientific Integrity:** NDVI decline is classified strictly as `OBSERVED_VEGETATION_DECLINE` / `ESTIMATED_VEGETATION_LOSS` — never `ILLEGAL_DEFORESTATION` or `CONFIRMED_TREE_REMOVAL` without field verification.
