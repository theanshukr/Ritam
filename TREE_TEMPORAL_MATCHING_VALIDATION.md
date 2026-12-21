# Tree Temporal Matching Validation Report

**Date:** 2026-12-21  
**Module:** `ai/ritam-vision-service/tree_intelligence/temporal_matcher.py`  
**Status:** **PASS** (Pipeline Logic & Synthetic Tests Passing; Live Detectree2 Crown Accuracy Remains `UNVERIFIED`)

---

## 1. Key Temporal Matching Improvements

1. **Registration Gate & Alignment:**
   - Rejects comparison immediately (`comparison_status: "REGISTRATION_FAILED"`) if `registration_result.processing_status == "REGISTRATION_FAILED"`.
   - Applies `transform_crowns_to_reference` to `current_crowns` when `registration_result.processing_status == "REGISTERED"`.
2. **NoData & Cloud Exclusion:**
   - Computes `valid_comparison_footprint` (`baseline_valid ∩ current_valid` minus cloud/shadow masks, clipped to `project_boundary_geojson`).
   - Returns `comparison_status: "INSUFFICIENT_EVIDENCE"` when coverage is below `min_coverage_pct` (configurable, default `20.0%`).
   - Uses `_is_inside_valid_zone(geom, valid_zone, min_overlap_ratio=0.5)` so crowns inside NoData/cloud holes or outside overlap are classified as `OUTSIDE_VALID_COMPARISON`—never `POTENTIAL_LOSS` or `POTENTIAL_NEW_GROWTH`.
3. **Metric CRS & Configurable Thresholds:**
   - Reprojects crown polygons to a local UTM CRS (`select_local_utm_crs`) for metric centroid distance, intersection, and IoU calculations while preserving `EPSG:4326` GeoJSON outputs.
   - `max_centroid_dist_m` (default `3.5 m`) and `min_match_score` (default `0.45`) remain configurable via API (`CompareRunsRequest` and `/tree-intelligence/compare-temporal`).

---

## 2. Synthetic & Regression Validation

- `test_coregistration_identical_and_1m_and_5m_shifts`: **PASS** — Verified that without co-registration, a 5 m shifted tree is falsely flagged as `POTENTIAL_LOSS`; with co-registration, it is aligned and classified as `PERSISTENT` (`potential_loss_count == 0`).
- `test_nodata_clouds_partial_overlap_and_insufficient_coverage`: **PASS** — Verified NoData exclusion, cloud-mask exclusion, partial overlap `INSUFFICIENT_EVIDENCE`, and zero false tree-loss classifications.
- `test_tiling_projection_dedup_and_temporal_matching`: **PASS** — Existing temporal matching & anomaly clustering test remains green.
- `Detectree2ComplianceIntegrationTest`: **PASS** — Spring Boot end-to-end compliance workflow, tenant isolation, and `TreeComparisonAssessment` persistence passed on H2GIS.
