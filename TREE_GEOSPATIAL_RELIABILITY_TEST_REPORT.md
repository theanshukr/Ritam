# Tree Geospatial Reliability Test Report

**Date:** 2026-12-21  
**Test Suites Executed:**
1. `ai/ritam-vision-service/.venv/Scripts/python.exe -m pytest tests/ -v`
2. `mvn -B test -Dgroups=postgres` (Live PostgreSQL 18.6 + PostGIS 3.7.0, Flyway `V1`–`V15`)
3. `mvn -B test -DexcludedGroups=postgres` (Full Spring Boot H2GIS Suite)

---

## 1. Execution Results

| Suite | Result | Counts / Timing | Status |
| :--- | :--- | :--- | :--- |
| Python Vision & Tree Intelligence (`pytest tests/ -v`) | **11 passed, 0 failed** (6 warnings) in `22.32 s` | Covers `test_tree_coregistration_and_nodata.py` (3), `test_tree_intelligence.py` (3), `test_vision_service.py` (5) | **PASS** |
| PostgreSQL 18.6 + PostGIS 3.7.0 (`PostgresPostGisIntegrationTest`) | **1 passed, 0 failed** | Validated 15 Flyway migrations (`V1`–`V15`), migrated `ritam_db` from `V14` to `V15`, verified spatial queries | **PASS** |
| Spring Boot H2GIS Suite (`mvn -B test -DexcludedGroups=postgres`) | **28 passed, 0 failed** in `39.709 s` | Includes `Detectree2ComplianceIntegrationTest` | **PASS** |
| Live Detectree2 `.pth` Inference on Windows Host | Not executed | `detectron2` wheel unavailable on Windows Python 3.12; no WSL2/Docker on host | **BLOCKED** |
| Empirical Accuracy on Indian Aerial Imagery | Not measured | No ground-truth-annotated Indian aerial/UAV dataset in repository | **UNVERIFIED** |

---

## 2. Synthetic Geospatial Fixture Matrix (`test_tree_coregistration_and_nodata.py`)

| Fixture Scenario | Expected Behavior | Result |
| :--- | :--- | :--- |
| Identical images | `REGISTERED`, `residual_error_m <= 0.25` | **PASS** |
| Images shifted by 1 m | `REGISTERED`, shift `0.5–1.5 m` | **PASS** |
| Images shifted by 5 m | `REGISTERED`, shift `4.4–5.6 m`, crown matched `PERSISTENT` | **PASS** |
| Different NoData regions | Valid footprints extracted; crown in NoData -> `OUTSIDE_VALID_COMPARISON` | **PASS** |
| Partial image overlap | Intersected valid comparison footprint; low overlap -> `INSUFFICIENT_EVIDENCE` | **PASS** |
| Clouds and masked areas | Cloud polygon subtracted; masked crown -> `OUTSIDE_VALID_COMPARISON` | **PASS** |
| Missing historical / current coverage | `INSUFFICIENT_EVIDENCE`, `potential_loss_count == 0` | **PASS** |
| Incorrect / missing CRS | `INVALID_GEOREFERENCING` + `REGISTRATION_FAILED` | **PASS** |
| Failed registration (uncorrelated noise) | `REGISTRATION_FAILED`, comparison rejected | **PASS** |
| Insufficient valid comparison area | `INSUFFICIENT_EVIDENCE`, zero false anomalies | **PASS** |

---

## 3. Geospatial Correctness Audit Summary

- **CRS & Projections:** Stored geometries remain `EPSG:4326` with PostGIS `GIST` spatial indexes; local metric areas and distances use auto-selected WGS84 UTM (`select_local_utm_crs`) with WGS84 ellipsoidal fallback.
- **Polygon Validity & Precision:** `make_valid` is applied after raster vectorization, reprojection, boolean difference/intersection, and registration warping.
- **Disclaimer:** All passing results above reflect software-layer geospatial pipelines and synthetic raster fixtures. Real-world Indian tree detection accuracy remains **UNVERIFIED** until WSL2/Docker `detectron2` runtime and labelled Indian UAV imagery are provided.
