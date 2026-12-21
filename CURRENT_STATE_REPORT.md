# RITAM — Current State Report

**Report Date:** 2026-12-21  
**Repository:** `c:\Users\MANIK MEHRA\RITAM`  
**Overall Maturity:** **Integrated Application (Hybrid Demo-Ready)**  

This document records the exact state of the RITAM codebase based on direct file inspection and live command execution (`pytest`, `npm run build`, `npm run lint`).

---

## 1. Executive Summary

RITAM has a functional GIS, mapping, authentication, and live Copernicus Sentinel-2 satellite analytics core, paired with several incomplete, mocked, or blocked subsystems:

- **Working end-to-end:** PostGIS project cadastre (EPSG:4326), MapTiler 2D raster tiles, MapTiler 3D DEM terrain, Copernicus Sentinel-2 L2A scene discovery, True Color & NDVI PNG overlays, NDVI change detection (`ChangeEvent` + `EvidenceRecord` persistence), OAuth2/JWT authentication, and Vite production bundling.
- **Existing but partial / stubbed:** Statutory compliance math (`ComplianceEngine`), SHA-256 file hashing, MinIO S3 storage config, `baselines` API routes, and SQLAlchemy/Alembic models for `tree_identities`, `baselines`, and `audit_logs`.
- **Mocked:** `AskRitamView.jsx` (canned static responses, no LLM/RAG backend), `EvidenceComplianceView.jsx` (hash checks against hardcoded component arrays), `compliance.py` (`GET /api/v1/compliance/{project_id}` returns hardcoded `800 / 1000`), and `mockData.js` (synthetic tree coordinates via `Math.sin`/`Math.cos`).
- **Broken / Failing:**
  - `POST /api/v1/field/trees/record` comments out `await db.commit()` (no DB persistence).
  - `backend/test_sentinel.py` fails pytest collection with `ImportError: cannot import name 'SatelliteService'`.
  - `backend/tests/test_monitoring.py::test_review_change_event_confirmed` fails in the current Python environment because `pytest-asyncio` is missing.
  - `frontend` `npm run lint` (`oxlint`) fails with **1 error** (`MapTilerProvider.js` invalid UTF-8 stream) and **13 warnings** (`react-hooks/exhaustive-deps` and `react(immutability)`).
  - `ai/skysplat-service/` + `diff-gaussian-rasterization-modified/` cannot compile or run inference due to missing `nvcc` / `CUDA_HOME` / MSVC C++ Build Tools on the Windows host, and Sentinel-2 (10m nadir) is incompatible with 3D Gaussian Splatting.

---

## 2. Everything Completed & Working

### 2.1 Backend (FastAPI + PostGIS + Sentinel Hub)
- **Authentication & RBAC (`backend/app/api/v1/endpoints/auth.py`, `backend/app/api/deps.py`, `backend/app/core/security.py`):**
  - `POST /api/v1/auth/login` and `POST /api/v1/auth/register` implemented with `bcrypt` password hashing and `HS256` JWT tokens.
  - Role-based access dependencies (`AUTHORITY`, `DEVELOPER`, `FIELD_OFFICER`, `ADMIN`) and tenant (`org_id`) scoping.
- **Projects & PostGIS Cadastre (`backend/app/api/v1/endpoints/projects.py`):**
  - `GET /api/v1/projects/` and `POST /api/v1/projects/` store and query `MULTIPOLYGON` geometries in `SRID=4326`.
  - Server-side geodetic area calculation in hectares via PostGIS `ST_Area(...geography) / 10000.0`.
- **Copernicus Sentinel-2 Integration (`backend/app/api/v1/endpoints/satellite.py`, `backend/app/services/satellite/sentinel.py`):**
  - Uses official `sentinelhub==3.11.5` SDK against Copernicus Data Space Ecosystem (CDSE) OAuth2.
  - Operational endpoints: `/scenes`, `/ndvi`, `/compare`, `/history`, `/ndvi-overlay`, and `/true-color`.
  - Server-side evalscripts generate RGBA NDVI overlays and True Color PNGs aligned to project bounding boxes.
- **Change Detection & Monitoring (`backend/app/api/v1/endpoints/monitoring.py`, `satellite.py`):**
  - Compares mean NDVI across before/after periods; `delta < -0.15` classifies `VEGETATION_LOSS` and persists `ChangeEvent` and `EvidenceRecord` rows.
  - `GET /api/v1/monitoring/` and `POST /api/v1/monitoring/{id}/review` handle alert retrieval and review.
- **Mitigation Actions & Summary Reports (`backend/app/api/v1/endpoints/actions.py`, `reports.py`):**
  - `GET/PATCH /api/v1/actions/` updates mitigation action records.
  - `GET /api/v1/reports/{id}/summary` aggregates `Project`, `MitigationAction`, and `EvidenceRecord` data.
- **Database Migrations (`backend/alembic/versions/`):**
  - `7e114bad7185_initial_schema.py` and `8f3a2b1c4d5e_add_satellite_scenes.py` define all 11 ORM models.

### 2.2 Frontend (React 19 + Vite 8 + Leaflet + MapTiler)
- **Production Build:** `npm run build` (`vite build`) succeeds cleanly (2,169 modules transformed, built in 9.30s into `frontend/dist/`).
- **Authentication & Navigation (`LoginView.jsx`, `LandingView.jsx`, `EditorialNav.jsx`, `App.jsx`):**
  - JWT login stored in `localStorage`; falls back to `DEFAULT_PROJECTS` in `mockData.js` if unauthenticated or API unavailable.
- **2D & 3D Spatial Mapping (`SpatialMap.jsx`, `SpatialMap2D.jsx`, `SpatialMap3D.jsx`):**
  - **2D (`Leaflet`):** MapTiler 512px raster tiles (`satellite-v4`, `hybrid`, `streets-v2`) with Sentinel-2 True Color and NDVI `L.imageOverlay` layers.
  - **3D (`@maptiler/sdk`):** WebGL terrain DEM elevation drape with pitch/bearing navigation and GeoJSON project boundaries.
- **Project Management & Satellite UI (`ProjectsView.jsx`, `NewProjectModal.jsx`, `CommandCenter.jsx`, `SatelliteMonitoring.jsx`):**
  - Interactive polygon drawing via `leaflet-draw`, area calculation via `@turf/turf`, forward/reverse geocoding via OpenStreetMap Nominatim (`GeocodingService.js`), and live Sentinel-2 scene/NDVI/overlay controls.

---

## 3. Existing (Partial, Stubbed, or Mocked)

| Subsystem | Location | Current State | What Is Missing |
|---|---|---|---|
| **Compliance Endpoint** | `backend/app/api/v1/endpoints/compliance.py` | Calls real `ComplianceEngine` math, but passes hardcoded `(800, 1000)` and `(1000, 1000)` | Query real `MitigationAction` aggregates from PostgreSQL |
| **Baselines API** | `backend/app/api/v1/endpoints/baselines.py` | `GET /` and `POST /` return static JSON `{"message": "..."}` | DB queries and persistence for `Baseline` model |
| **MinIO Object Storage** | `docker-compose.yml`, `backend/app/api/v1/endpoints/field.py` | MinIO container defined; `field.py` formats a fake `minio://bucket/trees/...` string | Actual S3/MinIO client (`boto3` or `minio`) upload logic |
| **Evidence Vault UI** | `frontend/src/components/EvidenceComplianceView.jsx` | Renders MoEFCC formulas and SHA-256 verification UI | Fetches nothing from backend; verifies against 2 hardcoded `evidenceRecords` |
| **Ask RITAM Copilot** | `frontend/src/components/AskRitamView.jsx` | Interactive prompt UI with suggested geospatial queries | Returns static canned UI text; zero LLM/RAG backend |
| **Tree Dataset** | `frontend/src/data/mockData.js` | Provides demo corridors and tree markers | Tree coordinates and hashes are synthetically generated with `Math.sin`/`Math.cos` |
| **SkySplat Assets** | `ai/skysplat-service/SkySplat/SkySplat-main-main/` | Full upstream source, `SkySplat_baseline.ckpt` (~30.7 MB), and `CreatDataset/example/` | Working CUDA build and cloud GPU inference service |
| **Documentation & Audits** | `docs/`, `MAP_ARCHITECTURE.md`, `*_AUDIT.md`, `*_REPORT.md` | Extensive specs and technical/satellite/3D audit reports | Ongoing alignment as stubs are replaced |

---

## 4. Broken & Not Working Properly

### 4.1 Backend Test Suite Failures
1. **Broken Legacy Test File (`backend/test_sentinel.py`):**
   - Running `pytest` from `backend/` aborts collection with:
     `ImportError: cannot import name 'SatelliteService' from 'app.services.satellite'`
2. **Async Test Failure (`backend/tests/test_monitoring.py::test_review_change_event_confirmed`):**
   - Running `python -m pytest tests/ -q` yields **45 passed, 1 failed**:
     `async def functions are not natively supported. You need to install a suitable plugin for your async framework, for example: pytest-asyncio`
   - Also raises `PytestUnknownMarkWarning` for `@pytest.mark.asyncio` and `PYTHONPATH` fails if `pytest` is invoked directly without `python -m pytest`.

### 4.2 Broken / Uncommitted API Logic
- **Field Tree Recording (`backend/app/api/v1/endpoints/field.py`):**
  - `POST /api/v1/field/trees/record` creates `TreeIdentity` (with a random `uuid.uuid4()` placeholder `mitigation_action_id`) and `EvidenceRecord`, but `# await db.commit()` is commented out on line 53 to avoid foreign-key errors. Nothing is saved to PostgreSQL.
  - `POST /api/v1/field/trees/{tag}/verify` returns a message string without updating any database row.

### 4.3 Frontend Linter Failures (`npm run lint` / `oxlint`)
- **1 Fatal Error:** `frontend/src/services/map/MapTilerProvider.js` fails to open with `"stream did not contain valid UTF-8"` (file encoding issue).
- **13 Warnings:**
  - `NewProjectModal.jsx:73` — `react(immutability)`: `updateGeometry` accessed during its own initialization.
  - `SpatialMap2D.jsx` & `SpatialMap3D.jsx` — multiple `react-hooks(exhaustive-deps)` warnings.

### 4.4 SkySplat 3D Gaussian Splatting (Blocked)
- **CUDA Extension Build Failure:** `diff-gaussian-rasterization-modified` fails to compile on the Windows host (`OSError: CUDA_HOME environment variable is not set`; `nvcc` and MSVC `cl.exe` are not configured in PATH).
- **Hardware & Imagery Constraints:** Local GPU has ~6 GB VRAM (RTX 4050 Laptop), and Sentinel-2 (10m nadir orthorectified imagery without RPCs) cannot be used for 3DGS reconstruction.

### 4.5 Security & Production Gaps
- Default fallback `SECRET_KEY` (`YOUR_SUPER_SECRET_KEY_HERE`) in backend config if `.env` is not overridden.
- `/api/v1/satellite/{id}/true-color` is unauthenticated to allow direct browser `<img>` / Leaflet overlay loading.
- Zero live database / live external API integration tests (all 45 passing unit tests use mocks).

---

## 5. Verification Snapshot (Observed Commands)

| Check | Command | Result |
|---|---|---|
| Frontend Production Build | `cd frontend && npm run build` | **PASSED** (built in 9.30s) |
| Frontend Linter | `cd frontend && npm run lint` | **FAILED** (1 error, 13 warnings) |
| Backend Pytest (default) | `cd backend && pytest -q` | **ERROR** (collection failed on `test_sentinel.py`) |
| Backend Pytest (`tests/`) | `cd backend && python -m pytest tests/ -q` | **45 passed, 1 failed** (`pytest-asyncio` missing) |
