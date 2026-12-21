# Detectree2 Geospatial Accuracy Audit

**Date:** 2026-12-21  
**Audited Modules:**
- `ai/ritam-vision-service/tree_intelligence/image_validator.py`
- `ai/ritam-vision-service/tree_intelligence/crown_postprocessor.py`
- `ai/ritam-vision-service/tree_intelligence/temporal_matcher.py`
- `ai/ritam-vision-service/tree_intelligence/detectree2_adapter.py`

**Test Verification (`2026-12-21`):** `pytest tests/ -v` -> `8 passed, 12 warnings in 9.21s`

---

## 1. Summary of Geospatial Audit Findings

| Audit Dimension | Implementation Status | Details & Findings |
| :--- | :--- | :--- |
| **CRS Storage & Normalization** | **IMPLEMENTED** | `crown_postprocessor.py` transforms raster pixel masks via `rasterio.features.shapes` + `tile_transform` and reprojects geometries to `EPSG:4326` using `pyproj.Transformer`. |
| **Area Calculation** | **IMPLEMENTED (Geodesic WGS84)** | `_compute_geodesic_area_sqm(geom_4326)` uses `pyproj.Geod(ellps="WGS84").geometry_area_perimeter(...)` to return area in `m²` (`abs(float(area))`). Accurate across India without UTM zone-boundary edge cases; PostGIS `ST_Area(geom::geography)` should be used for DB-side consistency. |
| **Distance Units** | **IMPLEMENTED (Meters)** | `temporal_matcher.py` computes geodesic centroid distance in meters (`max_centroid_dist_m=3.5`). |
| **Tile Overlap Duplicates** | **IMPLEMENTED** | `crown_postprocessor.py` deduplicates overlapping cross-tile crown polygons using IoU thresholding (`iou_threshold=0.45`). |
| **Invalid Geometry & Raster Rejection** | **IMPLEMENTED** | `validate_imagery_bytes` rejects rasters missing a CRS or affine geotransform (`INVALID_GEOREFERENCING`) and rejects excessive NoData (`max_nodata_pct=40.0`). |
| **Co-registration** | **PARTIAL / GAP** | `check_dataset_comparability` checks GSD ratio (`<= 3.0`) and footprint intersection (`fp_a.intersects(fp_b)`), and `temporal_matcher.py` allows a `3.5 m` centroid match radius. **No automated image-to-image co-registration or shift correction is implemented**; poorly orthorectified drone flights with `> 3.5 m` horizontal drift will produce false loss/gain pairs. |
| **No-Data Region Exclusion in Temporal Comparison** | **GAP IDENTIFIED** | `match_temporal_crowns(...)` filters crowns against `project_boundary_geojson`, **but does NOT accept or intersect a `nodata` / valid-data footprint mask** for baseline vs current rasters. A historical crown located inside a NoData/cloud-masked void of the post-completion orthomosaic risks being misclassified as lost/missing. |
| **Empirical Accuracy on Indian Imagery** | **UNVERIFIED / BLOCKED** | No live Detectree2 runtime on Windows host and no ground-truth-annotated Indian aerial/drone dataset in repository. |

---

## 2. Detailed Recommendations

1. **Enforce Valid-Data Intersection in `temporal_matcher.py`:** Export each raster's valid-data polygon (`nodata` excluded) in `EPSG:4326` from `image_validator.py` and intersect `valid_baseline ∩ valid_current ∩ project_boundary` inside `match_temporal_crowns`. Any crown outside the shared valid comparison zone should be tagged `OUTSIDE_VALID_COMPARISON` rather than `LOST` or `NEW`.
2. **Pre-Flight Co-Registration Check:** Require RTK/PPK georeferencing or ground-control-point (GCP) alignment (`RMSE <= 1.0 m`) before running temporal crown matching, and log horizontal offset diagnostics.
3. **Standardize DB-Side Spatial Checks:** Ensure PostGIS queries use `ST_IsValid` / `ST_MakeValid` and `geography` casts (`ST_Area(geom::geography)`, `ST_DWithin(a::geography, b::geography, 3.5)`) so database calculations match Python `Geod(ellps="WGS84")` results.
