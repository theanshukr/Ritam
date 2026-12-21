# RITAM — Full System Pre-Implementation Audit (Phases 1 & 2)

**Audit Date:** 2026-12-21  
**Scope:** Existing `backend-java/`, `frontend/`, `ai/ritam-doc-ai/`, `ordexa/ocr-service`, `ordexa/ai-service`, and local infrastructure.

---

## 1. Environment & Live Service Ground Truth

- **Java / Maven:** Eclipse Adoptium OpenJDK `17.0.20.1`, Apache Maven `3.9.16`.
- **Docker:** Not installed locally (`docker` CLI unavailable).
- **Local Services Checked:**
  - `localhost:5432` (PostgreSQL 18): **RUNNING**
  - `localhost:8091` (`ordexa/ocr-service` PaddleOCR): **NOT RUNNING** (code & PP-OCRv5 models present on disk)
  - `localhost:8092` (`ordexa/ai-service` Qwen3-VL-2B): **NOT RUNNING** (code & snapshot present on disk)
  - `localhost:8093` (`ai/ritam-doc-ai` Qwen adapter): **NOT RUNNING** (code present on disk)
  - `localhost:9000` (MinIO S3): **NOT RUNNING**
- **Configured Secrets (`backend/.env`):** `DATABASE_URL` (Supabase PostgreSQL pooler), `SENTINEL_CLIENT_ID`, `SENTINEL_CLIENT_SECRET`, `SECRET_KEY`.
- **Python GIS Packages:** `numpy`, `shapely`, `pyproj`, `fastapi`, `httpx` installed; `rasterio` missing.

---

## 2. Phase 1 & Phase 2 Feature Classification

| Phase | Feature | Classification | Notes |
|---|---|---|---|
| **Phase 1** | Document Upload (`/api/v1/documents/upload`) & MinIO | **Implemented, not integration-tested live** | Tested via MockMvc + `@MockBean ObjectStorageService` |
| **Phase 1** | Hybrid PDFBox + PaddleOCR (`HttpPaddleOcrClient`) | **Implemented, not integration-tested live** | Tested with real in-memory PDFBox PDFs; `PaddleOcrClient` mocked (`:8091` not running) |
| **Phase 1** | Qwen Document Intelligence (`ai/ritam-doc-ai` + `HttpQwenDocumentClient`) | **Implemented, not integration-tested live** | Adapter unit tests pass (2/2); Java test mocks `QwenDocumentClient` |
| **Phase 1** | Human Approval UI (`DocumentIntelligenceView.jsx`) | **Implemented and verified** | Builds cleanly in Vite; connected to `/api/v1/documents/*` |
| **Phase 2** | Coordinate Intelligence (Decimal/DMS/DDM/UTM) | **Implemented and verified** | 4 unit tests pass including `EPSG:32643` UTM->WGS84 |
| **Phase 2** | Geometry Generation, Validation & KML/KMZ/GeoJSON Import | **Implemented and verified** | Bowtie self-intersection, `< 3` vertex guard, KML/KMZ/GeoJSON tested |
| **Phase 2** | Live PostgreSQL/PostGIS Integration | **Implemented, not integration-tested live** | Tested on H2GIS `test` profile; live PostGIS test pending |
| **Phase 2** | React MapLibre UI (`GeospatialIntelligenceView.jsx`) | **Implemented and verified** | Builds cleanly in Vite; connected to `/projects/{id}/geospatial/*` |
| **Phase 3** | Spatial Baseline Engine | **Partially implemented (old stub)** | Only basic `baselines` CRUD exists; lacks pre-project windowing, multi-indicator stats, quality flags, and approval workflow |
| **Phase 4** | Satellite Intelligence (Modular Providers, SAR, Jobs, Assets) | **Partially implemented** | `HttpCopernicusClient` handles Sentinel-2 CDSE directly; lacks `SatelliteDataProvider` abstraction, Sentinel-1 SAR, async acquisition/processing jobs, and raster asset registry |

---

## 3. Identified Gaps to Resolve

1. **Live PostGIS Verification:** Verify native PostGIS `ST_Area`, `ST_Intersects`, `ST_IsValid`, and GIST indexing against PostgreSQL/PostGIS without mutating existing user data.
2. **Phase 4 Modular Provider & Async Pipeline:** Refactor satellite access behind `SatelliteDataProvider` (`Sentinel2Provider`, `Sentinel1Provider`, `WorldCoverProvider` / `DemProvider` adapters), add async `SatelliteAcquisitionJob` & `SatelliteProcessingJob` with deduplication, and add Python raster processing microservice (`ai/ritam-raster-service/`) for boundary clipping, cloud masking, NoData handling, and NDVI computation.
3. **Phase 3 Spatial Baseline Engine:** Build `V5__spatial_baselines_and_satellite_intelligence.sql`, baseline creation using **only approved project boundaries** (`projects.boundary`), configurable pre-project observation windows (distinguishing `approval_date` from `commencement_date`), scientific integrity & insufficient-imagery quality flags, baseline versioning, and human approval workflow.
4. **Unified Phases 1–4 Frontend:** Add `SpatialBaselineView.jsx` and upgrade `SatelliteMonitoring.jsx` + `LandingView`/`ProjectsView` unified lifecycle status indicator.
