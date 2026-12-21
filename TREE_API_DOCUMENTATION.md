# RITAM — Tree Intelligence API Documentation

## 1. Python Vision Microservice (`ai/ritam-vision-service`, Port `8095`)
- `GET /health` — Service status & Apache-2.0 license compliance.
- `GET /models/status` — Loaded device, `iou_threshold`, `class_agnostic_nms`, and 5-class tree taxonomy.
- `GET /models/registry` — Active & registered detector/segmenter metadata (`model_registry.json`).
- `GET /datasets/status` — Reports `READY` or `BLOCKED_BY_DATASET` with per-split image counts.
- `POST /detect` — Form `file`, optional `confidence_threshold`, `iou_threshold` -> deduplicated detections, `total_detected_objects`, `tree_count`, `count_by_class`, `confidence_distribution`, `uncertainty_indicator`.
- `POST /segment` — Form `file`, `boxes_json` -> cleaned SAM 2.1 segments with `segmentation_id`, `connected_components`, `mask_quality`, `area_pixels`, `area_pct`.
- `POST /analyze-evidence` — Unified pipeline (`GEOREFERENCED_GEOTIFF`, `GEOREFERENCED_AERIAL`, or `FIELD_PHOTO`). Returns `pipeline_status` (`COMPLETED_GEOREFERENCED`, `COMPLETED_NO_GEOREFERENCING`, `DETECTION_ONLY`, `MODEL_UNAVAILABLE`), `georeferencing_available`, `polygons_generated`, and per-segment `polygon_geojson` (`EPSG:4326`) when georeferenced.

## 2. Spring Boot Backend (`backend-java`, Port `8000`)
- `POST /api/v1/evidence/{evidenceId}/vision-analyze` — Calls `:8095/analyze-evidence`, persists `VisionAnalysisJob`, `VisionDetection`, and `VisionSegmentationResult` (including PostGIS `crown_polygon` when georeferenced).
- `GET /api/v1/evidence/{evidenceId}/vision-analysis` — Retrieves latest vision summary.
- `POST /api/v1/projects/{projectId}/tree-verification/stages` — Registers `T0_BASELINE`, `T1_POST_PLANTATION`, or `T2_SURVIVAL` stage.
- `GET /api/v1/projects/{projectId}/tree-verification/stages` — Lists observation stages.
- `POST /api/v1/projects/{projectId}/tree-verification/compare` — Compares baseline vs comparison stage crowns within `matchRadiusMeters`.
- `GET /api/v1/projects/{projectId}/tree-verification/matches` — Lists temporal match candidates (tenant-isolated).
