# RITAM — Post-Phase 8 Live Verification Report

**Report Date:** 2026-12-21  

---

## 1. Component Verification Matrix

| Component | Classification | Observed Evidence / Exact Blocker |
|---|---|---|
| **Local PostgreSQL 18 + PostGIS (`ritam_db`)** | **BLOCKED** | `postgresql-x64-18` is running on `localhost:5432`, but `postgis*` extension files are not installed in `C:\Program Files\PostgreSQL\18\share\extension\` (`docker` is not installed; `stackbuilder.exe` is present), and the `postgres` superuser password is required to create `ritam_db` / `ritam_user` and enable PostGIS. |
| **Flyway Migrations (`V1`–`V9`)** | **AUTOMATED TEST VERIFIED** | All `V1`–`V9` migrations validated against H2GIS in the automated suite (`mvn -B test`: 24/24 passed). Live PostgreSQL/PostGIS execution remains blocked until PostGIS is installed and credentials are provided. |
| **Live Vision Models (`PekingU/rtdetr_r50vd` + `facebook/sam2.1-hiera-tiny`)** | **LIVE VERIFIED** | Downloaded official Apache-2.0 checkpoints into gitignored `ai/ritam-vision-service/model_cache` and executed live GPU inference on `NVIDIA GeForce RTX 4050 Laptop GPU` (`torch 2.7.1+cu118`, `CUDA: True`). Peak GPU memory: `601.87 MB`. RT-DETR loaded in `57,928.1 ms` and detected 3 objects in `1,520 ms`; SAM 2.1 loaded in `43,409.7 ms` and segmented `13.54%` (`16,760 px`, `SAM2_MASK`) in `339 ms`. |
| **Spring Boot ↔ Vision Service ↔ Local Storage Integration** | **LIVE VERIFIED** | Live HTTP workflow (`Spring Boot :8000` -> `ritam-vision-service :8095` -> `./storage/ritam-live-p8`): `LIVE_VISION_STATUS: COMPLETED`, `DET_MODEL: PekingU/rtdetr_r50vd`, `SEG_MODEL: facebook/sam2.1-hiera-tiny`, `DET_COUNT: 3`, `SEG_AREA_PCT: 13.54`, annotated PNG saved to `local://ritam/tenants/.../vision-annotated/...png`. |
| **Copernicus CDSE (`Sentinel-2` / `Sentinel-1`)** | **BLOCKED** | `backend/.env` has `SENTINEL_CLIENT_ID` (len 39) and `SENTINEL_CLIENT_SECRET` (len 32); `https://identity.dataspace.copernicus.eu/auth/realms/CDSE/protocol/openid-connect/token` returned **`HTTP Error 401: Unauthorized`** (`invalid_client`). |
| **Python Raster Service (`ai/ritam-raster-service`)** | **LIVE VERIFIED** | Live `:8094/health` returned `{'status': 'UP', 'service': 'ritam-raster-service'}`; `pytest tests/ -v` passed **4/4** (`0.40s`) including real GeoTIFF NDVI & change detection. |
| **Phase 7–8 Live HTTP Workflow & Security (H2GIS Runtime)** | **LIVE VERIFIED** | Verified over HTTP against live Spring Boot (`:8000`): project creation, obligation creation, field inspection (`CREATED`), image upload (`SHA256`), validation (`VALID`, `BOUNDARY_OK: True`), live vision analysis, authority verification (`VERIFIED`), compliance generation (`INSUFFICIENT_EVIDENCE`), RBAC (`DEV_APPROVE_BLOCKED_STATUS: 403`), authority approval (`APPROVED`), PDF export (`200`, `b'%PDF-'`, `1076 bytes`), and cross-tenant isolation (`403`). |
| **Automated Regression Suite (Phases 1–8)** | **AUTOMATED TEST VERIFIED** | `cd backend-java && mvn -B test`: **24 passed, 0 failures, 0 errors, 0 skipped** (`36.281 s`). `cd ai/ritam-vision-service && .\.venv\Scripts\python.exe -m pytest tests/ -v`: **4 passed in 2.84s**. `cd frontend && npm run build`: **2176 modules, built in 2.36s**. |

---

## 2. Model Licensing & Scientific Limitations Observed
- **Licensing:** Both `PekingU/rtdetr_r50vd` and `facebook/sam2.1-hiera-tiny` are **Apache-2.0** licensed. Ultralytics YOLO (`AGPL-3.0`) is **not** used anywhere in RITAM.
- **Observed Limitation:** `PekingU/rtdetr_r50vd` is pretrained on COCO 80 general classes (not forestry/saplings/stumps), so on `frontend/src/assets/hero.png` it emitted COCO labels (`cell phone`, `suitcase`, `traffic light`). Domain-specific fine-tuning on RITAM-labelled environmental datasets is recommended before relying on class labels for automated ecological counts.

---

## 3. Remaining Blockers
1. **PostgreSQL 18 + PostGIS:** Run `C:\Program Files\PostgreSQL\18\bin\stackbuilder.exe` to install PostGIS for PostgreSQL 18, then create `ritam_user`, `ritam_db`, and `CREATE EXTENSION postgis;` using the `postgres` superuser password.
2. **Copernicus CDSE:** Generate active OAuth2 client credentials in the Copernicus Data Space Ecosystem User Dashboard (`shapps.dataspace.copernicus.eu`) and set `SENTINEL_CLIENT_ID` and `SENTINEL_CLIENT_SECRET` in `backend-java/.env`.

---

## 4. Exact Commands to Start Every Service

```powershell
# 1. Vision Service (:8095)
cd ai\ritam-vision-service
$env:VISION_LOCAL_FILES_ONLY = "true"
.\.venv\Scripts\python.exe -m uvicorn app.main:app --host 127.0.0.1 --port 8095

# 2. Raster Service (:8094)
cd ai\ritam-raster-service
.\.venv\Scripts\python.exe -m uvicorn app.main:app --host 127.0.0.1 --port 8094

# 3. Qwen Document & Advisory AI Service (:8093)
cd ai\ritam-doc-ai
python -m uvicorn app.main:app --host 127.0.0.1 --port 8093

# 4. Spring Boot Backend (:8000) — PostgreSQL/PostGIS mode (once PostGIS & .env are configured)
cd backend-java
mvn -B spring-boot:run

# 5. React Frontend (:5173)
cd frontend
npm run dev
```
