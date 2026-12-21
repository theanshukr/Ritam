# RITAM — Tree Verification Pipeline (Detectree2)

## 1. End-to-End Pipeline
1. **Imagery Upload & Validation (`POST /api/v1/projects/{projectId}/detectree2/datasets`):**
   - Stores original GeoTIFF in `ObjectStorageService` with SHA-256 duplicate prevention.
   - Calls Python `:8095/tree-intelligence/validate-imagery` (`image_validator.py`): inspects CRS, affine geotransform, bands, width/height, nodata %, and GSD (`m/px`).
   - Routes `gsd <= 0.25 m/px` to `DETECTREE2_CROWN_PIPELINE` (`ELIGIBLE`), `gsd >= 5.0 m/px` to `SENTINEL2_VEGETATION_PIPELINE` / `LANDSAT_VEGETATION_PIPELINE` (`UNSUPPORTED_RESOLUTION`), and high-nodata/corrupt rasters to `INSUFFICIENT_IMAGE_QUALITY`.
2. **Tiled Crown Detection (`POST /datasets/{datasetId}/detect`):**
   - `image_tiler.py` streams overlapping `512x512` (`overlap=64`) RGB tiles to stay within RTX 4050 `6 GB` VRAM.
   - `detectree2_adapter.py` runs Mask R-CNN tile inference (or reports `DETECTREE2_UNAVAILABLE` honestly when `detectron2`/checkpoint is absent).
   - `crown_postprocessor.py` converts masks to `EPSG:4326` polygons, computes geodesic areas (`m²`), deduplicates overlapping tile borders (`IoU >= 0.45`), and persists `TreeDetectionRun` + `TreeCrownDetection` (PostGIS `crown_geometry` & `centroid` with GiST indexes).
3. **Temporal Comparison (`POST /detectree2/compare`):**
   - Compares Historical Baseline vs Post-Completion crown polygons (`temporal_matcher.py`) and persists `TreeCrownTemporalMatch` & `TreeChangeAnomaly`.
4. **Human Review & Compliance (`POST /anomalies/{anomalyId}/review`):**
   - Authorized reviewers (`ADMIN`/`AUTHORITY`/`FIELD_OFFICER`) confirm loss, mark false positive, or dispatch Phase 7 `FieldInspection`; `ComplianceDecisionService` and `CentralizedReportingService` consume verified findings.
