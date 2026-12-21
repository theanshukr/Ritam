# RITAM — Detectree2 Integration Architecture Plan

**Date:** 2026-12-21  
**Stage:** Stage 1 Architecture & Feasibility Plan

---

## 1. Detectree2 Inspection & Model Selection
- **Upstream Repository:** `https://github.com/PatBall1/detectree2` (MIT License)
- **Core Architecture:** Mask R-CNN (typically `COCO-InstanceSegmentation/mask_rcnn_R_101_FPN_3x.yaml` via FAIR `detectron2`).
- **Upstream Pretrained Models (Zenodo):**
  - `230103_randresize_full.pth` — Multi-site tropical closed-canopy model (`Danum`, `Sepilok`, `Paracou`) with random-resize augmentation (selected as primary candidate configuration for cross-site scale transferability).
  - `220723_withParacouUAV.pth` — Tropical airplane + UAV RGB model.
  - `urban_trees_Cambridge20230630.pth` — Temperate urban tree model (Cambridge, UK).
  - `230717_base.pth` — Base tropical closed-canopy RGB model.
- **Geographic Caveat:** Models trained in Borneo/French Guiana/UK **cannot** be assumed accurate on Indian dry-deciduous, scrub, or peri-urban plantations without local validation against labelled Indian aerial imagery.
- **Windows Python 3.12 Runtime Compatibility:** `detectree2` (`2.1.2` on PyPI) depends on `detectron2`, which has no pre-built PyPI wheel for Windows Python 3.12. Therefore, `Detectree2Adapter` is architected to:
  1. Use native `detectree2` + `detectron2` when installed in a Linux/CUDA or MSVC-built environment, AND
  2. Provide a clean, honest Mask R-CNN / `DETECTREE2_UNAVAILABLE_FALLBACK` or torchvision Mask R-CNN adapter boundary with explicit `model_status` and `model_backend` reporting—never fabricating tree detections.

## 2. Integration Architecture Across RITAM
1. **Python Vision Service (`ai/ritam-vision-service/tree_intelligence/`):**
   - Modular package alongside existing RT-DETR + SAM 2.1 (`rtdetr_detector.py` and `sam2_segmenter.py` preserved untouched):
     - `image_validator.py`: Inspects GSD, pixel dimensions, bands, CRS, geotransform, nodata %, and routes imagery (`HIGH_RES_AERIAL_UAV` -> Detectree2; `SENTINEL_2` / `LANDSAT` -> satellite vegetation pipeline; invalid/low-res -> `UNSUPPORTED_RESOLUTION` / `INSUFFICIENT_IMAGE_QUALITY`).
     - `image_tiler.py`: Overlapping tile slicer (`tile_size=512`/`1024`, `overlap=64`) to stay safely within RTX 4050 (`6 GB` VRAM) and 16 GB RAM.
     - `detectree2_adapter.py`: Model loading/unloading, GPU memory check, tile-based Mask R-CNN crown inference, CPU fallback.
     - `crown_postprocessor.py` & `geospatial_projector.py`: Confidence filtering, cross-tile IoU deduplication, mask cleaning, `EPSG:4326` polygon projection, and crown area (`m²`) calculation.
     - `temporal_matcher.py`: Spatial intersection, centroid distance, IoU overlap, area similarity, 1-to-1 matching (`PERSISTENT`, `POTENTIAL_LOSS`, `AMBIGUOUS`, `EXISTING_CROWN`, `POTENTIAL_NEW_GROWTH`, `AMBIGUOUS_NEW_DETECTION`), and spatial anomaly clustering (`LOW`/`MEDIUM`/`HIGH`/`CRITICAL`).
     - `inference_pipeline.py`: End-to-end orchestrator + FastAPI routes (`/tree-intelligence/validate-imagery`, `/tree-intelligence/detect-crowns`, `/tree-intelligence/compare-temporal`, `/tree-intelligence/models`).
2. **PostgreSQL 18 + PostGIS 3.7 (`V14__detectree2_tree_verification.sql`):**
   - Forward-only Flyway migration preserving `V1`–`V13`:
     - `tree_verification_datasets` (`HISTORICAL_BASELINE`, `POST_COMPLETION`, GSD, CRS, quality status, object storage key, SHA-256).
     - `tree_detection_runs` (model name, version, config, detection count, total crown area, duration, status).
     - `tree_crown_detections` (`crown_geometry geometry(Geometry, 4326)` + GiST index, `centroid geometry(Point, 4326)`, `crown_area_sqm`, `confidence`).
     - `tree_crown_temporal_matches` (links historical & current detections, `matching_score`, `centroid_distance_m`, `overlap_score`, `temporal_status`).
     - `tree_change_anomalies` (`change_geometry geometry(Geometry, 4326)` + GiST index, `anomaly_type`, `severity`, `verification_status`, `related_obligation_id`).
     - `tree_verification_reviews` (audit trail: reviewer, previous/new status, comments, evidence ref, timestamp).
3. **Spring Boot Backend (`com.ritam.treeverification` + `ComplianceDecisionService` + `CentralizedReportingService`):**
   - Extends `ComplianceDecisionService` deterministically with Scenarios A–D (tree preservation, plantation obligation gap, `INSUFFICIENT_EVIDENCE` for Sentinel-2 vs UAV mismatch, confirmed potential loss).
   - Extends `CentralizedReportingService` (`COMPLETE_PROJECT` & `TREE_VERIFICATION` reports) with full 19-point traceability.
4. **React Frontend (`TreeVerificationView.jsx`, wired in `App.jsx`, `EditorialNav.jsx`, `client.js`):**
   - Overview KPIs, Historical vs Post-Completion comparison, Change Analysis, Anomaly Review Queue, and Compliance Summary — exposing GeoJSON without touching teammate-owned map files.
