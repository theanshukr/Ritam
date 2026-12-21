# RITAM — Phase 5: Environmental Change Detection

Phase 5 compares an **APPROVED Phase 3 Spatial Baseline** (`SpatialBaseline` + `SpatialBaselineVersion`) against subsequent satellite observations within an **APPROVED Phase 2 Project Boundary** (`ProjectGeometry` + `ProjectGeometryVersion`).

## Core Capabilities
1. **Prerequisite Validation:** Rejects unapproved project boundaries or unapproved baselines.
2. **Deterministic Raster Processing (`ai/ritam-raster-service`):**
   - `POST /process/change-detection` opens baseline and current GeoTIFFs with `rasterio`, validates CRS, clips to boundary GeoJSON, masks SCL cloud classes (`[0, 1, 3, 8, 9, 10]`) and NoData, computes `NDVI = (NIR - RED) / (NIR + RED)`, handles zero denominators, computes `NDWI = (GREEN - NIR) / (GREEN + NIR)` when Green band is present, extracts vector `change_zones` (`OBSERVED_VEGETATION_DECLINE`, `VEGETATION_IMPROVEMENT`), and exports a float32 `NDVI_DELTA_GEOTIFF`.
3. **Scientific Integrity:**
   - NDVI decline is classified strictly as `OBSERVED_VEGETATION_DECLINE` / `POTENTIAL_CHANGE` — never `ILLEGAL_DEFORESTATION` or `CONFIRMED_TREE_REMOVAL` without field verification.
   - Evidence quality (`HIGH`, `MEDIUM`, `LOW`, `INSUFFICIENT_DATA`) is calculated deterministically from valid-pixel coverage, cloud cover, and observation count.
4. **Qwen3-VL-2B Advisory Interpretation:**
   - Calls `ai/ritam-doc-ai` `POST /interpret-change` reusing the local `Qwen/Qwen3-VL-2B-Instruct` snapshot.
   - Automatically falls back to a deterministic structured summary (`aiStatus = "FALLBACK_DETERMINISTIC"`) if the AI service is offline or times out.
5. **Human Review Workflow:** Submit, Approve (`ADMIN`/`AUTHORITY`), Reject (`ADMIN`/`AUTHORITY`), and immutable `environmental_change_review_history`.
