# Tree Image Co-Registration Report

**Date:** 2026-12-21  
**Module:** `ai/ritam-vision-service/tree_intelligence/image_coregistration.py`  
**Endpoint:** `POST /tree-intelligence/coregister`  
**Status:** **PASS** (Automated Co-Registration & Quality Gating Implemented and Verified on Synthetic Shifted Rasters; Real-World Indian Orthomosaic Validation Remains `UNVERIFIED`)

---

## 1. Implemented Co-Registration Architecture

`coregister_imagery_bytes(...)` aligns post-completion (`current`) georeferenced imagery onto the historical (`baseline`) reference frame in an automatically selected local **UTM projected metric CRS** (`select_local_utm_crs`), while excluding NoData pixels:

1. **Pre-Flight Checks:** Verifies both rasters have valid CRS and affine geotransforms, and checks spatial overlap (`>= 32x32` valid overlapping pixels after NoData exclusion).
2. **Coarse Global Shift Estimation:** Runs 2D FFT Phase Correlation (`_phase_correlation_shift`) on valid-masked luminance channels (capped at `max_search_m=15.0 m`) to handle multi-meter offsets beyond local patch windows.
3. **Feature Detection & Matching:** Extracts Harris keypoints (`_detect_harris_keypoints`) on the reference image inside valid regions and matches patches using Normalized Cross-Correlation (`_ncc_match_patch`, `NCC >= 0.45`).
4. **Robust Outlier Rejection & Model Selection:** Runs RANSAC (150 iterations) fitting a configurable transformation model (`similarity` default: translation + rotation + uniform scale; `translation` and `affine` also supported).
5. **Geometric Distortion Guard (`_is_geometrically_acceptable`):** Rejects candidate transforms with `scale` outside `[0.85, 1.15]`, `|rotation| > 15°`, `shear > 0.08`, or determinant outside `[0.5, 2.0]`.
6. **Quality Gate & Rejection:** Requires `control_point_count >= min_control_points` (6), `inlier_count >= min_inliers` (4), `residual_error_m <= max_rmse_m` (1.5 m), and `registration_confidence >= min_confidence` (0.45). Otherwise returns `processing_status: "REGISTRATION_FAILED"` and blocks temporal matching.
7. **Crown Alignment (`transform_crowns_to_reference`):** Projects `current_crowns` to the metric CRS, applies the validated 2x3 transform, and reprojects back to `EPSG:4326`.

---

## 2. Recorded Metadata & Spring Boot Integration

`TreeComparisonAssessment` (`V15__tree_coregistration_and_nodata_coverage.sql`) persists:
- `registration_method`, `registration_status`, `control_point_count`, `inlier_count`, `residual_error_m`, `registration_confidence`, and `estimated_transform_json`.
- `Detectree2VerificationService.compareRuns(...)` invokes `VisionServiceClient.coregisterDetectree2Imagery(...)` when stored imagery is available and passes `registration_result` into `compareDetectree2Temporal`.

---

## 3. Verification Results

| Scenario | Outcome | Observed Result |
| :--- | :--- | :--- |
| Identical 0.10 m/px GeoTIFFs | **PASS** | `REGISTERED`, `residual_error_m <= 0.25`, `estimated_shift_m <= 0.25` |
| 1.0 m shifted GeoTIFF | **PASS** | `REGISTERED`, `0.5 <= estimated_shift_m <= 1.5`, `residual_error_m <= 0.5` |
| 5.0 m shifted GeoTIFF | **PASS** | `REGISTERED`, `4.4 <= estimated_shift_m <= 5.6`; same tree matched as `PERSISTENT` |
| Missing CRS / geotransform | **PASS** | Rejected with `REGISTRATION_FAILED` |
| Uncorrelated noise image | **PASS** | Rejected with `REGISTRATION_FAILED`; temporal comparison rejected |
| FastAPI `/tree-intelligence/coregister` | **PASS** | HTTP 200, `processing_status == "REGISTERED"` |
