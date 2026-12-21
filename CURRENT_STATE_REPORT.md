# RITAM — Full Project Audit & Current State Report

**Report Date:** 2026-12-21  
**Repository:** `c:\Users\MANIK MEHRA\RITAM`  
**Remote:** `https://github.com/meliorism01/Ritam.git` (`main`)  
**Overall Maturity:** **Integrated Application (Hybrid Demo-Ready)**  

This document is a complete technical audit and current-state assessment of the entire RITAM repository, based on direct source inspection and live command verification (`pytest`, `npm run build`, `npm run lint`).

---

## 1. Executive Summary

RITAM is an Environmental Intelligence & Spatial Monitoring platform combining a **FastAPI + PostgreSQL/PostGIS** backend, a **React 19 + Vite 8 + Leaflet + MapTiler 2D/3D** frontend, **Copernicus Data Space Ecosystem (CDSE) Sentinel-2** satellite analytics, and an isolated **SkySplat 3D Gaussian Splatting** research workspace.

At its current stage:
- **Core GIS, MapTiler 2D/3D mapping, JWT authentication, and live Copernicus Sentinel-2 NDVI/True-Color analytics are working end-to-end.**
- **Statutory compliance reporting, evidence hashing, and MinIO storage are partially implemented or stubbed.**
- **Ask RITAM AI Copilot, Evidence Vault UI verification, and micro-tree datasets are mocked/synthetic.**
- **Several concrete defects exist**, including a runtime `TypeError` in `GET /api/v1/compliance/{project_id}`, uncommitted DB transactions in `POST /api/v1/field/trees/record`, a broken legacy test file (`backend/test_sentinel.py`), a failing async test without `pytest-asyncio`, an invalid UTF-8 file error in `oxlint` (`MapTilerProvider.js`), and blocked CUDA compilation for `diff-gaussian-rasterization-modified` / SkySplat.

---

## 2. Repository Architecture Inventory

| Area | Path | Purpose | Status |
|---|---|---|---|
| **Backend API** | `backend/app/` | FastAPI v1 REST API, SQLAlchemy async ORM, PostGIS, Sentinel Hub SDK | **Working (with broken/stubbed endpoints)** |
| **DB Migrations** | `backend/alembic/` | Alembic async migrations (`7e114bad7185`, `8f3a2b1c4d5e`) | **Working** |
| **Backend Tests** | `backend/tests/`, `backend/test_sentinel.py` | Unit tests (mocked DB/Sentinel) + broken legacy root test | **Partial (45 pass, 1 fail, 1 collection error)** |
| **Frontend SPA** | `frontend/src/` | React 19 UI, Leaflet 2D, MapTiler 3D DEM, Turf.js, Nominatim | **Builds cleanly; linter fails** |
| **Infrastructure** | `docker-compose.yml` | Local PostgreSQL 15 & MinIO S3 containers | **Configured** |
| **AI / 3DGS** | `ai/skysplat-service/`, `diff-gaussian-rasterization-modified/` | SkySplat PyTorch baseline + uncompiled CUDA rasterizer | **Blocked (CUDA/MSVC missing)** |
| **Specifications & Audits** | `docs/`, `MAP_ARCHITECTURE.md`, `*_AUDIT.md`, `*_REPORT.md` | PRD, userflow, GIS/system architecture, satellite & 3D audits | **Existing** |

---

## 3. Everything Completed & Working

### 3.1 Backend Core, Auth & RBAC
- **Config & Security (`backend/app/core/config.py`, `security.py`, `backend/app/api/deps.py`):**
  - `pydantic-settings` configuration loading `.env` for DB, JWT, MinIO, and Copernicus CDSE credentials.
  - `bcrypt` password hashing and `HS256` JWT token issuance/validation.
  - Multi-role RBAC dependencies (`AUTHORITY`, `DEVELOPER`, `FIELD_OFFICER`, `ADMIN`) and organization (`organization_id`) tenant filtering.
- **Auth Routes (`backend/app/api/v1/endpoints/auth.py`):**
  - `POST /api/v1/auth/login` and `POST /api/v1/auth/register` are operational and wired to `LoginView.jsx`.

### 3.2 PostGIS Project Cadastre & Mitigation Workflows
- **Projects (`backend/app/api/v1/endpoints/projects.py`):**
  - `GET /api/v1/projects/` returns tenant-scoped projects with `ST_AsGeoJSON(Project.boundary)`.
  - `POST /api/v1/projects/` validates GeoJSON `Polygon`/`MultiPolygon`, normalizes to `MultiPolygon` (`SRID=4326`), computes geodetic area in hectares via PostGIS `ST_Area(...geography) / 10000.0`, and persists to PostgreSQL.
- **Monitoring & Actions (`backend/app/api/v1/endpoints/monitoring.py`, `actions.py`):**
  - `GET /api/v1/monitoring/` lists tenant-scoped `ChangeEvent` records.
  - `POST /api/v1/monitoring/{change_id}/review` confirms/rejects alerts and creates `MitigationAction` (`PLANNED`, 90-day deadline) on `CONFIRMED`.
  - `GET /api/v1/actions/` and `PATCH /api/v1/actions/{action_id}` manage mitigation actions.
- **Summary Reports (`backend/app/api/v1/endpoints/reports.py`):**
  - `GET /api/v1/reports/{project_id}/summary` aggregates `MitigationAction` quantities (`target_quantity`, `verified_quantity`, `surviving_quantity`), invokes `ComplianceEngine`, and returns the latest `EvidenceRecord`.

### 3.3 Copernicus Sentinel-2 Satellite Engine
- **Service & Endpoints (`backend/app/services/satellite/sentinel.py`, `backend/app/api/v1/endpoints/satellite.py`):**
  - Uses `sentinelhub==3.11.5` against Copernicus Data Space Ecosystem (CDSE) OAuth2.
  - **Working routes:**
    - `GET/POST /api/v1/satellite/{project_id}/scenes` — scene discovery by bounding box & cloud cover.
    - `GET/POST /api/v1/satellite/{project_id}/ndvi` — NDVI statistics and `SatelliteScene` persistence.
    - `GET/POST /api/v1/satellite/{project_id}/compare` — before/after NDVI differencing (`NDVI_VEGETATION_LOSS_THRESHOLD = -0.15`), persisting `ChangeEvent` + `EvidenceRecord` on loss.
    - `GET /api/v1/satellite/{project_id}/history` — historical `SatelliteScene` list.
    - `GET /api/v1/satellite/{project_id}/ndvi-overlay` — server-side evalscript RGBA PNG overlay.
    - `GET /api/v1/satellite/{project_id}/true-color` — server-side evalscript RGB PNG overlay.

### 3.4 Database Schema & Migrations
- **11 ORM Models (`backend/app/models/`):** `User`, `Organization`, `Project`, `Baseline`, `MitigationAction`, `TreeIdentity`, `SatelliteScene`, `ChangeEvent`, `EvidenceRecord`, `AuditLog`, `Base`.
- **2 Alembic Migrations (`backend/alembic/versions/`):** `7e114bad7185_initial_schema.py` and `8f3a2b1c4d5e_add_satellite_scenes.py`.

### 3.5 Frontend Application (`frontend/`)
- **Production Bundle:** `npm run build` (`vite build`) succeeds cleanly (2,169 modules, 9.30s, output in `frontend/dist/`).
- **2D Spatial Map (`SpatialMap2D.jsx`):** Leaflet 1.9 with MapTiler 512px raster tiles (`satellite-v4`, `hybrid`, `streets-v2`) and Sentinel-2 True Color / NDVI `L.imageOverlay` rendering.
- **3D Terrain Map (`SpatialMap3D.jsx`):** `@maptiler/sdk` WebGL terrain DEM elevation drape with pitch/bearing controls and GeoJSON project boundaries.
- **Project Registration (`ProjectsView.jsx`, `NewProjectModal.jsx`):** Interactive `leaflet-draw` polygon capture, `@turf/turf` area calculation, and OpenStreetMap Nominatim geocoding (`GeocodingService.js`).
- **Operational Views (`CommandCenter.jsx`, `SatelliteMonitoring.jsx`, `LoginView.jsx`, `LandingView.jsx`, `EditorialNav.jsx`):** Connected to `apiClient` (`frontend/src/api/client.js`).

---

## 4. Everything Existing (Partial, Stubbed, or Mocked)

| Component / File | What Exists | Limitation / Gap |
|---|---|---|
| `backend/app/api/v1/endpoints/baselines.py` | `GET /` and `POST /` route handlers | Returns static JSON `{"message": "..."}`; no DB queries or `Baseline` persistence |
| `backend/app/services/compliance_engine.py` | Real MoEFCC survival (`>= 70%`) and verification (`>= 80%`) math | Used correctly by `reports.py`, but miscalled by `compliance.py` |
| `docker-compose.yml` & MinIO config | MinIO container + `MINIO_*` settings in `config.py` | No `boto3`/`minio` Python client; `field.py` only formats a fake `minio://bucket/trees/...` string |
| `frontend/src/components/EvidenceComplianceView.jsx` | Compliance formula UI & SHA-256 verification input | Evaluates against 2 hardcoded in-memory `evidenceRecords` instead of backend API |
| `frontend/src/components/AskRitamView.jsx` | Natural-language geospatial query UI | Returns static canned response text; no LLM, RAG, or backend endpoint exists |
| `frontend/src/data/mockData.js` | Demo corridors, stats, and micro-tree grid generator | Tree coordinates and `sha256Proof` values are synthetically generated with `Math.sin`/`Math.cos`; `App.jsx` falls back to `PROJECTS` when unauthenticated |
| `ai/skysplat-service/SkySplat/SkySplat-main-main/` | Upstream SkySplat PyTorch code, `checkpoints/SkySplat_baseline.ckpt` (~30.7 MB), `CreatDataset/example/` | Isolated research directory; no FastAPI routes, no frontend integration, and unbuilt CUDA dependency |
| `diff-gaussian-rasterization-modified/` | C++/CUDA rasterizer source (`setup.py`, `.cu`, `.cpp`) | Uncompiled on host |

---

## 5. Everything Broken & Not Working Properly

### 5.1 Runtime Bug in Compliance Endpoint
- **`backend/app/api/v1/endpoints/compliance.py` (line 13):**
  - Calls `ComplianceEngine.assess_compliance_status(survival, verification)` with **2 arguments**, while `ComplianceEngine.assess_compliance_status(target_trees: int, verified_trees: int, survival_rate: float)` requires **3 arguments**.
  - Calling `GET /api/v1/compliance/{project_id}` raises **`TypeError`** at runtime (in addition to passing hardcoded `800, 1000` placeholder values).

### 5.2 Uncommitted Field / Tree Persistence
- **`backend/app/api/v1/endpoints/field.py`:**
  - `POST /api/v1/field/trees/record` computes a real SHA-256 digest and constructs `TreeIdentity` (with a random `uuid.uuid4()` placeholder `mitigation_action_id`) and `EvidenceRecord`, but **`# await db.commit()` is commented out on line 53** to avoid foreign-key errors. Nothing is persisted to PostgreSQL.
  - `POST /api/v1/field/trees/{tag}/verify` returns a success string without updating any database record.

### 5.3 Backend Test Suite Failures
- **`backend/test_sentinel.py`:**
  - Running `pytest` from `backend/` aborts collection with:
    `ImportError: cannot import name 'SatelliteService' from 'app.services.satellite'`
- **`backend/tests/test_monitoring.py::test_review_change_event_confirmed`:**
  - Running `python -m pytest tests/ -q` results in **45 passed, 1 failed**:
    `Failed: async def functions are not natively supported. You need to install a suitable plugin for your async framework, for example: pytest-asyncio`
  - Running `pytest tests/` without `python -m pytest` also fails collection with `ModuleNotFoundError: No module named 'app'`.
  - All 45 passing unit tests rely on mocked DB/Sentinel Hub responses; **0 live integration tests** exist.

### 5.4 Frontend Linter Failures (`npm run lint` / `oxlint`)
- **1 Fatal Error:** `frontend/src/services/map/MapTilerProvider.js` fails to open with `"stream did not contain valid UTF-8"`.
- **13 Warnings:**
  - `frontend/src/components/NewProjectModal.jsx:73` (`react(immutability)`): `updateGeometry` accessed during its own initialization.
  - `frontend/src/components/SpatialMap2D.jsx` & `SpatialMap3D.jsx`: `react-hooks(exhaustive-deps)` warnings.

### 5.5 SkySplat 3D Gaussian Splatting (Blocked)
- **Compilation Failure:** Building `diff-gaussian-rasterization-modified` fails on Windows with `OSError: CUDA_HOME environment variable is not set`; `nvcc` and MSVC `cl.exe` are missing from `PATH`.
- **Runtime / Data Incompatibility:** Local GPU (~6 GB VRAM RTX 4050 Laptop) is undersized for 3DGS, and Sentinel-2 (10m nadir orthorectified imagery without RPCs) cannot be used for 3DGS reconstruction.

### 5.6 Security & Production Readiness Gaps
- Default fallback `SECRET_KEY = "YOUR_SUPER_SECRET_KEY_HERE"` in `backend/app/core/config.py` if `.env` is omitted.
- `GET /api/v1/satellite/{project_id}/true-color` does not require JWT auth (left open for direct `<img>`/Leaflet overlay loading).

---

## 6. Observed Verification Results

| Check | Command | Outcome |
|---|---|---|
| Frontend Production Build | `cd frontend && npm run build` | **PASSED** (2,169 modules, 9.30s) |
| Frontend Linter (`oxlint`) | `cd frontend && npm run lint` | **FAILED** (1 error, 13 warnings) |
| Backend Pytest (default) | `cd backend && pytest -q` | **COLLECTION ERROR** (`test_sentinel.py` `ImportError`) |
| Backend Pytest (`tests/`) | `cd backend && python -m pytest tests/ -q` | **45 passed, 1 failed** (`pytest-asyncio` missing) |
