# RITAM — End-to-End Test Results

**Execution Date:** 2026-12-21

---

## 1. Live PostgreSQL 18 + PostGIS 3.7 + Vision (`:8095`) E2E Execution
- **Stack:** `Spring Boot :8000` (`ritam_db`, `ritam_user`, PostgreSQL `18.6`, PostGIS `3.7.0`, `LocalFileStorageService`) + `ritam-vision-service :8095` (`CUDA RTX 4050`).
- **Measured Results:**
  - `GET /actuator/health` -> `UP`; `GET :8095/health` -> `UP (1.1.0)`
  - `POST /api/v1/projects/` -> `201` (`16 ms`, PostGIS `ST_Area = 1732.5186830358505 ha`)
  - `POST /api/v1/documents/upload` (`mvp_scanned_ec.pdf`) -> `201` (`99 ms`, `SHA-256 = 3b67e85daff1af3d`)
  - `POST /geospatial/coordinates` + `PUT /boundary` + `POST /boundary/approve` -> `201/200/200` (`77 ms`, `VALID`, `APPROVED`)
  - `POST /api/v1/evidence/{id}/vision-analyze` (`hero.png`) -> `200` (`6,732 ms`, `STATUS=COMPLETED`, `DETS=1`, `SEG_PCT=13.27%`)
  - `POST /api/v1/evidence/{id}/authority-review` -> `200` (`VERIFIED`, `BOUNDARY_OK=True`)
  - `POST /compliance-decisions` (run twice) + `/decide` -> `201/201/200` (`99 ms`, `C1=C2=PENDING_VERIFICATION`, `DECIDED=APPROVED`)
  - `GET /compliance-decisions/{id}/report.pdf` -> `200` (`%PDF-`, `1,076` bytes)
  - `POST /api/v1/reports/generate` + `/download` -> `201/200` (`86 ms`, `%PDF-`, `1,541` bytes)
  - Cross-tenant `Org B -> Org A` `GET /projects/{id}` -> **`403`**

---

## 2. Automated Test Suites

| Suite | Command | Result | Duration |
|---|---|---|---|
| **PostgreSQL 18 + PostGIS Test** | `mvn -B test -Dtest=PostgresPostGisIntegrationTest -Dgroups=postgres` | **`1/1 PASSED`** | Included in `1m 6s` run |
| **H2GIS Java Regression Suite** | `mvn -B test -DexcludedGroups=postgres` | **`27/27 PASSED`** | `32.520 s` |
| **Python Vision Service** | `ai\ritam-vision-service\.venv\Scripts\python.exe -m pytest tests/ -v` | **`5/5 PASSED`** | `13.32 s` |
| **Python Raster Service** | `ai\ritam-raster-service\.venv\Scripts\python.exe -m pytest tests/ -v` | **`4/4 PASSED`** | `2.56 s` |
| **Python Doc-AI Service** | `..\ritam-vision-service\.venv\Scripts\python.exe -m pytest tests/ -v` | **`2/2 PASSED`** | `0.01 s` |
| **RT-DETR 5-Class Head Smoke Test** | `python training\train_rtdetr.py --smoke-test` | **`PASSED` (`cuda`)** | `< 10 s` |
| **Frontend Production Build** | `cd frontend && npm run build` | **`PASSED` (`2,178` modules)** | `2.45 s` |

---

## 3. Blocked / External Dependencies
- **Live Copernicus CDSE (`INFRA-02`):** `401 invalid_client` on OAuth2 token endpoint.
- **Tree-Specific Fine-Tuning & Accuracy Metrics:** `BLOCKED_BY_DATASET` (zero labeled drone/field tree images in repo).
- **Live `:8091` PaddleOCR + `:8093` Qwen:** Not launched during this run (previously live-verified in `125.5 s`).
