# RITAM — Environmental Intelligence & Compliance Platform

> **Honest Engineering State:** RITAM's Java 21 / Spring Boot backend (Phases 1–10 + Detectree2 Tree Verification), PostgreSQL 18 + PostGIS 3.7 Flyway schema (`V1`–`V15`), React 19 + Vite frontend, and Python AI/Raster/Vision microservices compile and pass automated H2GIS (`28/28`), live PostgreSQL/PostGIS (`1/1`), Python (`11/11`), and Vite build checks. Native `detectree2`/`detectron2` `.pth` inference on Windows Python 3.12 remains **BLOCKED** (requires WSL2 Ubuntu or Docker + NVIDIA Container Toolkit), and empirical crown accuracy on Indian aerial imagery remains **UNVERIFIED**.

---

## 1. Project Overview

**RITAM** (Environmental Intelligence Platform) connects statutory environmental obligations from infrastructure clearance documents to spatial baselines, satellite monitoring, environmental change detection, AI risk scoring, field evidence verification, individual tree crown intelligence, compliance decisions, departmental reporting, and a project environmental digital twin.

Intended end-to-end operational loop:
`Environmental Clearance PDFs → Spatial Baseline → Satellite & UAV Monitoring → Change Detection → Tree Crown Verification → Field Evidence Vault → Compliance Decision Engine → Reporting & Digital Twin`.

---

## 2. Core Capabilities

- **AI Document Intelligence (Phase 1):** PDF ingestion, digital text extraction, PaddleOCR fallback, and structured extraction via `Qwen/Qwen3-VL-2B-Instruct` (`ai/ritam-doc-ai`) with page-level source attribution and human approval history.
- **Project Geospatial Intelligence (Phase 2):** Coordinate parsing (decimal, DMS, UTM), CRS identification, GeoJSON/KML/KMZ import, polygon validation, and PostGIS `EPSG:4326` persistence.
- **Spatial Baseline Engine (Phase 3):** Approved project baseline snapshots, land-cover/vegetation reference metrics, and baseline versioning.
- **Satellite Intelligence (Phase 4):** Copernicus Data Space Ecosystem (CDSE) Sentinel-1/Sentinel-2 integration (`backend-java` + `ai/ritam-raster-service`) for NDVI/EVI/NDMI raster processing and GeoTIFF clipping.
- **Environmental Change Detection (Phase 5):** Multi-temporal satellite vegetation change tracking and spatial anomaly generation.
- **AI Risk Intelligence (Phase 6):** Obligation-level risk scoring, deadline tracking, alert generation, and human review workflows.
- **Field Verification & Evidence Vault (Phase 7):** Inspection assignments, SHA-256 deduplicated evidence storage (`LocalFileStorageService` / `ObjectStorageService`), EXIF/GPS validation, RT-DETR (`PekingU/rtdetr_r50vd`) detection, and SAM 2.1 (`facebook/sam2.1-hiera-tiny`) segmentation (`ai/ritam-vision-service`).
- **Individual Tree Crown Intelligence (`detectree2` Pipeline):**
  - Imagery GSD (`<= 0.25 m/px`), CRS, and per-band NoData validation (`image_validator.py`).
  - NoData- and cloud-aware valid-data footprint extraction and `INSUFFICIENT_EVIDENCE` coverage gating (`compute_valid_comparison_footprint`).
  - Automated image-to-image co-registration (`image_coregistration.py`) using FFT phase correlation, Harris keypoints, NCC patch matching, RANSAC (`similarity`/`translation`/`affine`), geometric distortion guards, and `REGISTRATION_FAILED` rejection.
  - Overlapping tile inference adapter (`detectree2_adapter.py`), cross-tile IoU deduplication (`crown_postprocessor.py`), and NoData-excluded metric temporal matching (`temporal_matcher.py`).
- **Compliance Decision Engine (Phase 8):** Authority-gated compliance assessments, evidence traceability, and decision audit trails.
- **Reporting & Departmental Communication (Phase 9) & Environmental Digital Twin (Phase 10):** Centralized report generation, departmental correspondence, and unified historical project state views.

---

## 3. System Architecture

```mermaid
flowchart LR
    UI["React 19 + Vite Frontend<br/>(MapLibre / MapTiler / Verification UI)"] -->|REST + JWT| API["Java 21 Spring Boot Backend<br/>(backend-java)"]
    API -->|JPA / Hibernate Spatial / Flyway V1-V15| DB[("PostgreSQL 18 + PostGIS 3.7")]
    API -->|ObjectStorageService| FS["Local Filesystem / MinIO Storage"]
    API -->|HTTP| DOC["ai/ritam-doc-ai<br/>(PaddleOCR + Qwen3-VL-2B)"]
    API -->|HTTP| RASTER["ai/ritam-raster-service<br/>(Rasterio / GDAL / NDVI)"]
    API -->|HTTP| VISION["ai/ritam-vision-service<br/>(RT-DETR / SAM 2.1 / Detectree2 Pipeline)"]
    API -.->|OAuth2 / Catalog| CDSE["Copernicus CDSE<br/>(External Credentials Required)"]
```

---

## 4. Technology Stack

| Layer | Technologies | Role |
| :--- | :--- | :--- |
| **Backend** | Java 21, Spring Boot 3.3.5, Maven, Spring Security (JWT + BCrypt), Spring Data JPA, Hibernate Spatial, Flyway | Multi-tenant REST APIs, compliance workflows, PostGIS persistence |
| **Database** | PostgreSQL 18.6, PostGIS 3.7.0, `uuid-ossp`, H2GIS (`test` profile) | Spatial storage (`EPSG:4326`, `GIST` indexes), migrations `V1`–`V15` |
| **Frontend** | React 19, Vite 8, MapLibre GL / Leaflet / MapTiler | Project cadastre, monitoring, verification, compliance & reporting UI |
| **AI & Vision** | Python 3.12, FastAPI, PyTorch `2.7.1+cu118`, Rasterio, Shapely, PyProj, SciPy, RT-DETR, SAM 2.1, PaddleOCR, Qwen3-VL-2B | Document OCR/extraction, raster NDVI, vision detection, co-registration, NoData & temporal crown logic |
| **Storage** | `LocalFileStorageService` (`ObjectStorageService` abstraction) | Tenant-scoped SHA-256 evidence & raster asset storage |

---

## 5. Completed Work

### Implemented and Tested (Automated Suites)
- Java 21 Spring Boot backend modules across Phases 1–10 and `treeverification` (`Detectree2ComplianceIntegrationTest`, `28/28` H2GIS tests passing).
- PostgreSQL 18.6 + PostGIS 3.7.0 connectivity and Flyway migrations `V1`–`V15` (`PostgresPostGisIntegrationTest`, `1/1` passing).
- Python `ai/ritam-vision-service` NoData footprint extraction, cloud-mask subtraction, `INSUFFICIENT_EVIDENCE` gating, Harris+NCC+RANSAC co-registration, `REGISTRATION_FAILED` gating, and metric temporal matching (`11/11` `pytest` passing on synthetic fixtures).
- React + Vite production bundle (`vite build`, `2,179` modules) and `TreeVerificationView.jsx` (`oxlint` `0` errors).

### Implemented but Not Fully Validated on Real Production Data
- `ai/ritam-doc-ai` (PaddleOCR + `Qwen/Qwen3-VL-2B-Instruct`) end-to-end extraction on a full corpus of real environmental clearance PDFs.
- `image_coregistration.py` accuracy across diverse real-world multi-date Indian drone orthomosaics (currently validated on synthetic shifted/noisy GeoTIFFs).
- Frontend runtime E2E across all Phase 1–10 views connected simultaneously to live Java + Python + PostgreSQL services.

### Partially Implemented
- `detectree2` live model execution (`detectree2_adapter.py` is implemented with lazy loading and honest `DETECTREE2_UNAVAILABLE` fallback, awaiting Linux/WSL2 `detectron2` runtime).
- Copernicus CDSE live imagery retrieval (provider code implemented; live OAuth2 requires valid user-supplied client credentials).

---

## 6. Pending Work

1. **Native Detectree2/Detectron2 Runtime Setup:** Provision WSL2 Ubuntu 22.04 + CUDA or Docker + NVIDIA Container Toolkit so `detectron2` + `detectree2` `.pth` checkpoints (`250312_flexi.pth`, `230103_randresize_full.pth`) load natively.
2. **Indian High-Resolution Aerial/Drone Imagery Acquisition:** Acquire georeferenced (`<= 0.25 m/px` GSD, valid CRS) multi-date orthomosaics over Indian infrastructure/plantation sites.
3. **Labelled Indian Ground-Truth Dataset Preparation:** Annotate individual tree crowns across Indian biomes (dry deciduous, peri-urban, compensatory plantation saplings).
4. **Empirical Model Accuracy Evaluation:** Measure Precision, Recall, F1, Crown IoU, Count MAE, and FP/FN rates on Indian imagery.
5. **Independent Co-Registration & Compliance Policy Validation:** Benchmark co-registration RMSE and calibrate `min_coverage_pct` / `max_centroid_dist_m` thresholds with environmental domain experts.
6. **Production Deployment & Hardening:** Containerize services, configure MinIO/S3 object storage, and provision production secrets.

---

## 7. Known Issues, Limitations & Broken Components

1. **Native Detectree2 / Detectron2 Inference (`BLOCKED`)**
   - **Component:** `ai/ritam-vision-service/tree_intelligence/detectree2_adapter.py`
   - **Observed Behavior:** Returns `DETECTREE2_UNAVAILABLE` on Windows host.
   - **Root Cause:** `detectron2` has no pre-built PyPI wheel for Windows Python 3.12; WSL2, Docker, and MSVC `cl.exe` are not installed on the current host.
   - **Impact:** Live `.pth` tree crown inference cannot run natively on Windows without WSL2/Docker.
   - **Next Action:** Provision WSL2 Ubuntu 22.04 + CUDA or Docker GPU container (see `DETREE2_NATIVE_RUNTIME_VALIDATION.md`).

2. **Empirical Tree Crown Accuracy on Indian Imagery (`UNVERIFIED`)**
   - **Component:** Detectree2 pretrained weights (`230103_randresize_full`, `250312_flexi`)
   - **Observed Behavior:** No Indian labelled aerial/drone dataset exists in the repository (existing SkySplat `JAX_Tile_068_RGB_*.tif` samples lack CRS/geotransform and are rejected as `INVALID_GEOREFERENCING`).
   - **Root Cause:** Absence of georeferenced Indian training/validation imagery.
   - **Impact:** Pretrained tropical/urban weights cannot be assumed accurate for Indian species or saplings.
   - **Next Action:** Collect and annotate Indian UAV orthomosaics before compliance sign-off.

3. **Copernicus CDSE Live OAuth2 (`BLOCKED` without external credentials)**
   - **Component:** `backend-java` Copernicus CDSE integration
   - **Observed Behavior:** Token exchange fails (`401 invalid_client`) unless valid CDSE credentials are supplied in `.env`.
   - **Root Cause:** External credential configuration required.
   - **Impact:** Live Sentinel-1/2 scene downloads require valid CDSE account credentials.
   - **Next Action:** Populate valid CDSE client credentials in `backend-java/.env`.

4. **Legacy Python `backend/` Directory (`PARTIAL` / Superseded)**
   - **Component:** `backend/` (original FastAPI prototype)
   - **Observed Behavior:** Superseded by `backend-java/` for primary Phases 1–10 persistence and security.
   - **Impact:** Use `backend-java/` as the authoritative backend.

---

## 8. Installation and Local Setup

### Prerequisites
- **Java 21** & **Maven 3.9+**
- **PostgreSQL 18** with **PostGIS 3.7+** (`ritam_db`, `ritam_user`)
- **Python 3.12** (for `ai/ritam-vision-service`, `ai/ritam-raster-service`, `ai/ritam-doc-ai`)
- **Node.js 20+** & **npm** (for `frontend/`)

### Environment Configuration
Copy `backend-java/.env.example` to `backend-java/.env` and set safe local values (never commit `.env`):
```env
SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/ritam_db
SPRING_DATASOURCE_USERNAME=ritam_user
SPRING_DATASOURCE_PASSWORD=<your-local-password>
JWT_SECRET=<your-local-256bit-secret>
STORAGE_PROVIDER=local
LOCAL_STORAGE_ROOT=./storage/ritam
```

### Run Commands
```powershell
# 1. Java Backend (after loading backend-java/.env)
cd backend-java
mvn spring-boot:run

# 2. Python Vision Service
cd ai\ritam-vision-service
.\.venv\Scripts\python.exe -m uvicorn app.main:app --host 0.0.0.0 --port 8003

# 3. Frontend
cd frontend
npm install
npm run dev
```

---

## 9. Database and Migrations

- **Primary Database:** PostgreSQL 18.6 + PostGIS 3.7.0 (`uuid-ossp`, `GIST` spatial indexes, `EPSG:4326` geometry columns).
- **Test Profile:** H2GIS (`application-test.yml`) for isolated automated unit/integration tests.
- **Flyway Migrations (`backend-java/src/main/resources/db/migration/`):** `V1` through `V15` verified against live PostgreSQL 18.6 (`V15__tree_coregistration_and_nodata_coverage.sql` adds `valid_footprint`, `excluded_nodata_footprint`, `valid_coverage_pct`, and `tree_comparison_assessments`).

---

## 10. Testing and Verification

Latest verified execution results:

| Check | Command | Result |
| :--- | :--- | :--- |
| **Python Vision & Tree Suite** | `ai\ritam-vision-service\.venv\Scripts\python.exe -m pytest tests/ -v` | **11 passed, 0 failed** (`22.32 s`, synthetic + API tests) |
| **Live PostgreSQL + PostGIS (V1–V15)** | `mvn -B test -Dgroups=postgres` (in `backend-java/`, with `.env` loaded) | **1 passed, 0 failed** (`PostgresPostGisIntegrationTest`) |
| **Spring Boot H2GIS Suite** | `mvn -B test -DexcludedGroups=postgres` (in `backend-java/`) | **28 passed, 0 failed** (`39.709 s`) |
| **Frontend Production Build** | `npm run build` (in `frontend/`) | **PASS** (`2,179` modules, `2.26 s`) |
| **Frontend Tree UI Lint** | `npx oxlint src/components/TreeVerificationView.jsx` | **0 errors** (2 warnings) |
| **Live Detectree2 `.pth` Inference** | N/A | **BLOCKED** (Windows host lacks `detectron2` wheel / WSL2 / Docker) |

---

## 11. Project Status

| Component | Status | Evidence | Remaining Work |
| :--- | :--- | :--- | :--- |
| Spring Boot Backend (Phases 1–10) | **COMPLETE** (Core/API) | `28/28` H2GIS tests passing | Live external service E2E hardening |
| PostgreSQL 18 + PostGIS 3.7 (`V1`–`V15`) | **COMPLETE** | `PostgresPostGisIntegrationTest` passed | Production DB sizing & backups |
| NoData & Cloud Footprint Exclusion | **COMPLETE** (Synthetic) | `test_tree_coregistration_and_nodata.py` | Validate on real Indian orthomosaics |
| Image Co-Registration Pipeline | **COMPLETE** (Synthetic) | `test_tree_coregistration_and_nodata.py` | Validate on multi-date real UAV flights |
| Temporal Crown Matching | **COMPLETE** (Synthetic) | `test_tree_intelligence.py` + `test_tree_coregistration_and_nodata.py` | Calibrate thresholds with field data |
| Detectree2 Native Model Runtime | **BLOCKED** | `detectron2` unavailable on Windows Python 3.12 | Provision WSL2 Ubuntu / Docker GPU |
| Indian Tree Accuracy Evaluation | **UNVERIFIED** | 0 labelled Indian aerial datasets in repo | Acquire & annotate Indian UAV imagery |
| Copernicus CDSE Live Fetch | **BLOCKED** (Credentials) | Requires valid CDSE OAuth2 credentials | Configure production CDSE client |
| Frontend Build & Tree UI | **COMPLETE** (Build/Lint) | `vite build` + `oxlint` (`0` errors) | Full live multi-service QA |

---

## 12. Roadmap

1. Provision WSL2 Ubuntu 22.04 + CUDA / Docker GPU container for `detectron2` + `detectree2` (`250312_flexi.pth`).
2. Acquire georeferenced Indian UAV/aerial imagery and build a ground-truth crown validation set.
3. Run empirical Precision/Recall/F1/IoU/Count MAE benchmarks and fine-tune if required.
4. Connect valid Copernicus CDSE credentials and run full live multi-service E2E verification.
