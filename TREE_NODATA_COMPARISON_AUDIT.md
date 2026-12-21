# Tree NoData Comparison Audit

**Date:** 2026-12-21  
**Status:** **PASS** (Implementation & Synthetic Verification Complete; Live Detectree2 Inference Remains `BLOCKED` on Windows Host)

---

## 1. Objective & Resolved Gap

Previously, `image_validator.py` exported only the rectangular raster bounding box (`footprint_4326`), and `temporal_matcher.py` did not intersect or exclude NoData or cloud-masked regions when comparing historical baseline and post-completion crowns. A historical crown located inside a NoData or cloud-masked void of the post-completion orthomosaic could therefore be misclassified as `POTENTIAL_LOSS`.

---

## 2. Implemented NoData-Aware Pipeline

1. **Per-Band & Mask Extraction (`ai/ritam-vision-service/tree_intelligence/image_validator.py`):**
   - `_extract_valid_pixel_mask(src, external_cloud_mask)` combines `src.dataset_mask() > 0` (internal/sidecar `.msk` and alpha masks), per-band `src.nodatavals`, floating-point `NaN`/`Inf` checks, and optional external cloud/shadow masks.
   - `_mask_to_4326_polygon` vectorizes valid regions via `rasterio.features.shapes`, repairs topology with `shapely.validation.make_valid`, and reprojects to `EPSG:4326`.
   - `validate_imagery_bytes` now returns `valid_footprint_4326`, `excluded_nodata_footprint_4326`, `valid_area_sqm`, `excluded_area_sqm`, and `valid_coverage_pct` alongside `footprint_4326`.
2. **Valid Comparison Footprint Intersection (`compute_valid_comparison_footprint`):**
   - Computes `baseline_valid ∩ current_valid`, subtracts `baseline_cloud_mask_geojson` and `current_cloud_mask_geojson` when provided, and clips to `project_boundary_geojson`.
   - Computes `valid_comparison_area_sqm`, `reference_area_sqm`, `excluded_area_sqm`, `excluded_geometry_4326`, and `valid_coverage_pct`.
   - Enforces configurable `min_coverage_pct` (default `20.0%`); if `valid_comparison_area_sqm <= 0` or `valid_coverage_pct < min_coverage_pct`, returns `status: "INSUFFICIENT_EVIDENCE"` with zero false `POTENTIAL_LOSS` or `POTENTIAL_NEW_GROWTH` classifications.
3. **Database & API Persistence (`V15__tree_coregistration_and_nodata_coverage.sql`):**
   - Added `valid_footprint`, `excluded_nodata_footprint`, and `valid_coverage_pct` to `tree_verification_datasets` (with `GIST` index `idx_tvd_valid_footprint`).
   - Added `tree_comparison_assessments` table (with `GIST` index `idx_tca_cmp_valid_fp`) and exposed it via `GET /api/v1/projects/{projectId}/detectree2/comparisons`.

---

## 3. Verification Summary

| Check | Outcome | Notes |
| :--- | :--- | :--- |
| Raster NoData & per-band validity extraction | **PASS** | Verified in `test_nodata_clouds_partial_overlap_and_insufficient_coverage` |
| Cloud/shadow mask subtraction | **PASS** | Verified via `current_cloud_mask_geojson`; boundary-touching holes handled via `_is_inside_valid_zone` (`>= 50%` interior overlap) |
| Insufficient coverage -> `INSUFFICIENT_EVIDENCE` | **PASS** | Verified for partial overlap (`min_coverage_pct=50.0`) |
| Flyway `V15` migration on PostgreSQL 18.6 + PostGIS 3.7.0 | **PASS** | `PostgresPostGisIntegrationTest` passed (`PG_EXIT=0`) |
| Real Indian aerial/cloud-masked orthomosaic validation | **UNVERIFIED / BLOCKED** | No Indian labelled aerial dataset or Linux `detectron2` runtime on host |
