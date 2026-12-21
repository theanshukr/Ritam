# RITAM — Environmental Intelligence & Spatial Monitoring Platform

**RITAM** is an integrated geospatial compliance, satellite monitoring, and environmental intelligence platform built with **FastAPI**, **PostgreSQL + PostGIS**, **React 19 + Vite**, **Leaflet**, **MapTiler 2D/3D**, and **Copernicus Sentinel-2 (CDSE)**.

---

## Completion Status So Far

RITAM is currently an **Integrated Application (Hybrid Demo-Ready)**. Core GIS, authentication, MapTiler 2D/3D mapping, and live Copernicus Sentinel-2 spectral analytics are operational end-to-end, while object storage persistence, live LLM querying, field tree DB commits, and 3D Gaussian Splatting (SkySplat) remain partial, mocked, or blocked.

| Module | Completion | Status | Notes |
|---|---|---|---|
| **Core GIS & Project Cadastre** | ~95% | Working | PostGIS `MULTIPOLYGON` (EPSG:4326), geodetic area in hectares (`ST_Area`), Leaflet-Draw + Nominatim geocoding |
| **MapTiler 2D & 3D Mapping** | ~95% | Working | 512px 2D raster tiles (`satellite-v4`, `hybrid`, `streets-v2`) + `@maptiler/sdk` 3D DEM terrain drape |
| **Sentinel-2 Satellite Engine** | ~90% | Working | Copernicus CDSE OAuth2 + `sentinelhub==3.11.5` evalscripts for True Color & NDVI PNG overlays |
| **Vegetation Change Detection** | ~85% | Working | Mean NDVI differencing (`delta < -0.15` triggers `VEGETATION_LOSS` `ChangeEvent` + `EvidenceRecord`) |
| **Auth & RBAC** | ~90% | Working | OAuth2 password flow + HS256 JWT + `bcrypt` + role checks (`AUTHORITY`, `DEVELOPER`, `FIELD_OFFICER`, `ADMIN`) |
| **Statutory Compliance Engine** | ~50% | Partial | Real MoEFCC survival/verification math in `ComplianceEngine` and `/reports/{id}/summary`; `/compliance/{id}` still returns hardcoded demo values |
| **Evidence Vault & MinIO S3** | ~30% | Partial / Stub | Backend computes real SHA-256 hashes; MinIO S3 upload is a stubbed URI string; frontend `EvidenceComplianceView` checks static arrays |
| **Field & Tree Registry** | ~20% | Broken / Synthetic | `POST /field/trees/record` has `db.commit()` commented out; frontend `mockData.js` generates synthetic tree coordinates |
| **Ask RITAM AI Copilot** | ~10% | Mocked | Static React UI (`AskRitamView.jsx`) with canned responses; no LLM/RAG backend |
| **SkySplat 3D Reconstruction** | ~10% | Blocked | Checkpoint & example dataset present under `ai/skysplat-service/`, but `diff-gaussian-rasterization-modified` fails to build without `nvcc` / MSVC Build Tools; Sentinel-2 (10m) is also incompatible with 3DGS |

For a full breakdown of what is completed, working, existing, and broken, see [CURRENT_STATE_REPORT.md](CURRENT_STATE_REPORT.md).

---

## Architecture Overview

```text
Frontend (React 19 + Vite 8 + Leaflet + @maptiler/sdk + Turf.js)
   │
   ▼  REST / JSON / PNG Blob
Backend (FastAPI + Async SQLAlchemy + GeoAlchemy2)
   ├── /api/v1/auth        ──► JWT + bcrypt + RBAC
   ├── /api/v1/projects    ──► PostgreSQL / PostGIS (SRID 4326)
   ├── /api/v1/satellite   ──► Copernicus Data Space Ecosystem (Sentinel-2 L2A)
   ├── /api/v1/monitoring  ──► ChangeEvent detection & review
   ├── /api/v1/actions     ──► MitigationAction tracking
   ├── /api/v1/reports     ──► Statutory compliance aggregation
   ├── /api/v1/compliance  ──► ComplianceEngine (placeholder endpoint params)
   ├── /api/v1/field       ──► Tree & photo SHA-256 (uncommitted DB session)
   └── /api/v1/baselines   ──► Baseline stub endpoints
```

---

## Tech Stack

- **Frontend:** React 19, Vite 8, Leaflet 1.9, Leaflet-Draw, `@maptiler/sdk` 4.1, `@turf/turf` 7.4, `lucide-react`, `oxlint`
- **Backend:** Python 3.12+, FastAPI, Uvicorn, SQLAlchemy (asyncpg), GeoAlchemy2, Shapely, Alembic, `sentinelhub==3.11.5`, `python-jose`, `bcrypt`
- **Database & Storage:** PostgreSQL 15 + PostGIS, MinIO (defined in `docker-compose.yml`)
- **AI / 3D Research (Isolated):** PyTorch + SkySplat (`ai/skysplat-service/`) and `diff-gaussian-rasterization-modified/`

---

## Quick Start

### 1. Infrastructure (PostgreSQL + MinIO)
```bash
docker compose up -d
```

### 2. Backend (FastAPI)
```bash
cd backend
python -m venv venv
# Activate venv (Windows PowerShell: .\venv\Scripts\Activate.ps1)
pip install -r requirements.txt
cp .env.example .env   # Configure DATABASE_URL, SECRET_KEY, SENTINEL_CLIENT_ID/SECRET
alembic upgrade head
uvicorn app.main:app --reload --port 8000
```

### 3. Frontend (React + Vite)
```bash
cd frontend
npm install
# Create .env with VITE_MAPTILER_API_KEY and VITE_API_URL=http://localhost:8000
npm run dev
```

### 4. Verification Commands
- **Frontend build:** `cd frontend && npm run build`
- **Frontend lint:** `cd frontend && npm run lint`
- **Backend tests:** `cd backend && python -m pytest tests/`

---

## Key Documentation

- [CURRENT_STATE_REPORT.md](CURRENT_STATE_REPORT.md) — Current operational status, working vs. broken inventory, and verification results
- [docs/prd.md](docs/prd.md) — Product requirements & operational loop
- [docs/userflow.md](docs/userflow.md) — User roles, screens, and workflows
- [docs/architecture.md](docs/architecture.md) & [docs/GIS_ARCHITECTURE.md](docs/GIS_ARCHITECTURE.md) — System and GIS design
- [MAP_ARCHITECTURE.md](MAP_ARCHITECTURE.md) — MapTiler & Sentinel-2 layer architecture
