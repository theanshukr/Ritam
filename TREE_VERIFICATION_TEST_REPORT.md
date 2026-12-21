# RITAM — Tree Verification Test Report

**Execution Date:** 2026-12-21  
**Overall Software Test Status:** **`PASS`** *(Accuracy evaluation on Indian aerial imagery: `BLOCKED` by missing dataset & `detectron2` Windows wheel)*

## 1. Python Vision & Detectree2 Tests (`pytest tests/ -v`)
- **Command:** `ai\ritam-vision-service\.venv\Scripts\python.exe -m pytest tests/ -v`
- **Result:** **`8 passed in 8.85s`**:
  - `test_imagery_validation_and_routing_rules`: UAV `0.05 m` -> `ELIGIBLE`; Sentinel-2 `10 m` -> `UNSUPPORTED_RESOLUTION` (`SENTINEL2_VEGETATION_PIPELINE`); `60%` nodata -> `INSUFFICIENT_IMAGE_QUALITY`; incomparable datasets rejected.
  - `test_tiling_projection_dedup_and_temporal_matching`: `512`/`80`-px overlapping tiling, `EPSG:32643` -> `EPSG:4326` projection, cross-tile duplicate rejection, 1-to-1 temporal matching (`1` persistent, `1` loss, `1` new growth, `2` anomalies).
  - `test_detectree2_adapter_honest_status_and_fastapi_routes`: `/tree-intelligence/models` & `/tree-intelligence/validate-imagery`.
  - Plus all `5` existing RT-DETR + SAM 2.1 tests.

## 2. Java PostgreSQL 18 + PostGIS 3.7 Test (`V14`)
- **Command:** `mvn -B test -Dtest=PostgresPostGisIntegrationTest -Dgroups=postgres`
- **Result:** **`Tests run: 1, Failures: 0, Errors: 0, Skipped: 0`** (Flyway `V1`–`V14` validated, Hibernate `ddl-auto: validate` passed).

## 3. Java H2GIS Regression & Detectree2 Integration Suite
- **Command:** `mvn -B test -DexcludedGroups=postgres`
- **Result:** **`Tests run: 28, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS` in `38.413 s`), including `Detectree2ComplianceIntegrationTest` verifying `UNSUPPORTED_RESOLUTION` rejection (`400`), duplicate SHA-256 rejection (`400`), `ELIGIBLE` upload, crown persistence, temporal comparison, `403` RBAC on anomaly review, `CONFIRMED_LOSS` -> `NON_COMPLIANT`, and `403` tenant isolation.

## 4. Frontend Build & Lint
- `npm run build`: **`PASSED`** (`2,179` modules, `881 ms`).
- `npx oxlint src/components/TreeVerificationView.jsx`: **`0 errors`**, `2` React Compiler warnings.
