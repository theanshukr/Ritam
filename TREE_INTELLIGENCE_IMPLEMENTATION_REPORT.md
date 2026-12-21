# RITAM — Tree Intelligence Implementation Report

**Date:** 2026-12-21  
**Final Verdict:** **`COMPLETED WITH DATASET DEPENDENCY`**

> All architecture, post-processing, SAM 2.1 mask processing, GeoTIFF-to-EPSG:4326 polygonization, model registry, training/evaluation pipeline, Flyway `V13` schema, Java persistence, and `T0`/`T1`/`T2` temporal verification foundations are implemented and verified. Real-world tree-specific model weights and empirical detection accuracy (`mAP`/`MAE`/`RMSE`) remain **BLOCKED BY DATASET** until labeled drone/field tree imagery is curated.

---

## 1. Previous Problems and Root Causes
1. **Unmodified COCO 80-Class Weights:** `PekingU/rtdetr_r50vd` only knows 80 COCO classes (`pottedplant` only; zero `tree`/`sapling` classes).
2. **Duplicate Predictions on Identical Boxes:** `post_process_object_detection` lacked class-agnostic IoU NMS, returning 3 COCO labels on the exact same bounding box (`[12.63, 6.06, 329.4, 360.52]`).
3. **Discarded Segmentation Masks:** `Sam2Segmenter` computed pixel area and discarded masks without polygonization or georeferencing.
4. **Disconnected Persistence & No Temporal Verification:** `VisionAnalysisJob` lacked `modelVersion`, `modelMode`, `treeCount`, `crownPolygon` (`geometry(Geometry, 4326)`), and `T0`/`T1`/`T2` comparison.

## 2. RT-DETR Fixes (`rtdetr_detector.py`, `tree_taxonomy.py`)
- Implemented `postprocess_detections`: confidence filtering, image-bound coordinate clipping, normalized `bbox_norm`, deterministic sorting, and configurable class-agnostic/class-aware IoU NMS (`VISION_IOU_THRESHOLD=0.50`).
- Created canonical 5-class taxonomy (`0: sapling`, `1: mature_tree`, `2: tree_stump`, `3: fallen_tree`, `4: dead_tree`); explicitly prohibits mapping `pottedplant` to `tree`.
- Added `summarize_counts`: returns `total_detected_objects`, `tree_count` (`0` for `COCO_PRETRAINED`), `count_by_class`, `confidence_distribution`, and `uncertainty_indicator`.

## 3. SAM 2.1 Integration & Mask-to-Polygon (`sam2_segmenter.py`, `geospatial_polygon_service.py`)
- Added `clean_binary_mask` (connected-component noise removal via `scipy.ndimage.label`), `compute_mask_iou` duplicate-mask suppression (`VISION_MASK_DEDUP_IOU=0.75`), and per-segment `mask_quality`.
- Preserves masks in memory for `mask_to_epsg4326_geojson`: reads GeoTIFF affine transform & CRS via `rasterio`, vectorizes with `rasterio.features.shapes`, validates/simplifies with `shapely` (`make_valid`), and reprojects to `EPSG:4326` via `pyproj`.
- Enforces honest mode separation (`GEOREFERENCED_GEOTIFF`, `GEOREFERENCED_AERIAL`, `FIELD_PHOTO`): unreferenced field photos set `georeferencing_available = false` and never fabricate polygons.

## 4. Dataset Readiness & Training Pipeline (`ai/datasets/`, `training/`)
- Created `ai/datasets/tree_detection/` and `ai/datasets/tree_segmentation/` (`dataset.yaml`, `class_mapping.json`, `README.md`, `train/`/`validation/`/`test/` splits).
- Implemented `dataset_utils.py` (COCO validation, site-level anti-leakage check, YOLO-to-COCO converter), `evaluate_tree_detector.py`, and `train_rtdetr.py` (tuned for RTX 4050 `6 GB` VRAM).
- **Model Evaluation Status:** **`BLOCKED_BY_DATASET`** (`0` annotated tree images currently in repo; no fabricated metrics).
- **Training Head Smoke Test (`train_rtdetr.py --smoke-test`):** **PASSED** on `cuda` (`num_labels=5`, `logits_shape=[1, 300, 5]`, `pred_boxes_shape=[1, 300, 4]`).

## 5. Backend Integration & Flyway `V13`
- Added [V13__tree_intelligence_and_temporal_verification.sql](file:///c:/Users/MANIK%20MEHRA/RITAM/backend-java/src/main/resources/db/migration/V13__tree_intelligence_and_temporal_verification.sql) (`V1`–`V12` untouched): extended `vision_analysis_jobs`, `vision_detections`, `vision_segmentation_results` (with `crown_polygon geometry(Geometry, 4326)` + GiST index), and added `tree_observation_stages` & `tree_temporal_matches` (+ GiST index).
- Updated [FieldVerificationService.java](file:///c:/Users/MANIK%20MEHRA/RITAM/backend-java/src/main/java/com/ritam/field/service/FieldVerificationService.java) to persist `modelVersion`, `modelMode`, `treeCount`, `crownPolygon`, etc.
- Added [TreeVerificationService.java](file:///c:/Users/MANIK%20MEHRA/RITAM/backend-java/src/main/java/com/ritam/tree/service/TreeVerificationService.java) & [TreeVerificationController.java](file:///c:/Users/MANIK%20MEHRA/RITAM/backend-java/src/main/java/com/ritam/tree/controller/TreeVerificationController.java) for `T0_BASELINE`, `T1_POST_PLANTATION`, `T2_SURVIVAL` registration and spatial matching.

## 6. Automated Testing & Live GPU Benchmarks
- **Python Vision Suite (`pytest tests/ -v`):** **`5 passed in 13.32s`** (NMS deduplication, clipping, taxonomy guard, SAM 2.1 mask cleaning, GeoTIFF `EPSG:32643` -> `EPSG:4326` polygonization, async jobs, `BLOCKED_BY_DATASET` evaluation).
- **Live GPU Deduplication Benchmark (`RTX 4050`, `hero.png`):**
  - `detection_count`: `1` (reduced from `3`; `suppressed_duplicates: 2`), `tree_count: 0`, `uncertainty_indicator: HIGH_UNCERTAINTY_COCO_WEIGHTS`
  - `det_ms: 6237` (cold load + detect), `seg_ms: 714`, `seg_area_pct: 13.27%`, `gpu_peak_mb: 601.87 MB`
- **Live PostgreSQL 18 + PostGIS 3.7 (`PostgresPostGisIntegrationTest -Dgroups=postgres`):** **`1/1 PASSED`** (`V13` applied & Hibernate validated).
- **H2GIS Regression Suite (`mvn -B test -DexcludedGroups=postgres`):** **`27/27 PASSED`** in `32.520 s` (including `TreeIntelligenceAndTemporalVerificationTest`).

## 7. Security & Remaining Limitations
- Tenant isolation verified (`403` cross-org on `/tree-verification/matches`).
- Zero AGPL-3.0 dependencies (`Apache-2.0` only); `.env`, model caches, and teammate map files untouched.
- **Remaining Limitation:** Annotated UAV/field tree dataset required before fine-tuning `rtdetr_tree_v1`.
