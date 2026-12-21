# RITAM — MVP Infrastructure Verification Report

**Report Date:** 2026-12-21  

| Component | Classification | Observed Evidence / Exact Blocker |
|---|---|---|
| **Local PostgreSQL 18 + PostGIS (`ritam_db`)** | **BLOCKED** | `postgresql-x64-18` is running on `localhost:5432`, but `postgis*` extension is not installed in `C:\Program Files\PostgreSQL\18\share\extension\` and `postgres` superuser password is required to create `ritam_db`/`ritam_user`. Spring Boot `application.yml` & `.env.example` are configured for `ritam_db`/`ritam_user`. |
| **Flyway Migrations (`V1`–`V5`)** | **IMPLEMENTED BUT NOT LIVE VERIFIED** | Ready to run against `ritam_db` once PostGIS is installed and credentials are provided. |
| **Local Filesystem Storage (`STORAGE_PROVIDER=local`)** | **LIVE VERIFIED & AUTOMATED TEST VERIFIED** | `LocalFileStorageServiceTest` (**2/2 passed**: upload, download, delete, SHA-256, duplicate rejection, path traversal rejection). Live Spring Boot (`:8000`) stored uploaded PDF & GeoTIFF under `./storage/ritam-mvp-test/` (`local://ritam/...`) and verified SHA-256 download match (`True`). |
| **Python Raster Service (`ai/ritam-raster-service/.venv`)** | **LIVE VERIFIED** | `rasterio 1.5.2` installed in isolated `.venv`. `3/3` pytest tests passed + live `POST :8094/process/geotiff` returned `HTTP 200` (`ndvi_mean: 0.6`). |
| **Live AI Pipeline (`Spring Boot -> PaddleOCR -> Qwen`)** | **LIVE VERIFIED** | Uploaded a real scanned PDF (`mvp_scanned_ec.pdf`) -> `POST /api/v1/documents/{id}/process` returned `200 REVIEW_PENDING` (`125,515 ms`), extracting `Yamuna Floodplain Restoration Zone`, `tender_holder: DDA`, `developer: EcoRestore Pvt Ltd`, coordinates `(28.7041, 77.5028)`, and `1` obligation -> approved (`200 APPROVED`). **Two real runtime bugs caught & fixed:** `HttpPaddleOcrClient` (`LinkedMultiValueMap` instead of reactive `MultipartBodyBuilder`) and `HttpClientConfig` (`HTTP_1_1` + 180s timeout for FastAPI/Uvicorn). |
| **Copernicus CDSE (`Sentinel-2` / `Sentinel-1`)** | **BLOCKED** | Existing `backend/.env` credentials returned `HTTP 401 invalid_client`. Providers remain implemented cleanly. |
| **Spring Boot Automated Suite (`mvn -B test`)** | **AUTOMATED TEST VERIFIED** | **18/18 tests passed** (H2GIS `test` profile). |
| **React Frontend Non-Map Verification** | **AUTOMATED TEST VERIFIED** | `npm run build` (`vite build`) **PASSED** (`1.90s`, `2172` modules); map components left untouched as instructed. |
