# RITAM — Tree Detection, Counting & Segmentation Pipeline Audit

**Audit Date:** 2026-12-21  
**Mode:** Read-Only Architecture, Code, Dataset & Live Inference Audit (no code, migrations, or map components modified)

---

## 1. Executive Summary

RITAM has a working, permissively licensed (Apache-2.0) **computer vision service scaffolding** (`ai/ritam-vision-service`) integrated into Phase 7 (`FieldVerificationService` + `V8` tables). However, **it is NOT yet a tree detection, individual tree counting, tree crown segmentation, or temporal plantation verification system**.

Specifically:
- **RT-DETR (`PekingU/rtdetr_r50vd`)** is running unmodified **COCO 80-class pretrained weights** (`pottedplant` only; zero `tree`, `sapling`, `stump`, or `shrub` classes) and lacks duplicate-box / class-agnostic NMS postprocessing (verified live returning 3 different COCO classes on the exact same bounding box).
- **SAM 2.1 (`facebook/sam2.1-hiera-tiny`)** performs promptable mask segmentation from detector bounding boxes, computes `area_pixels` and `area_pct`, and **discards the binary mask**, outputting **no** polygons, GeoJSON, or PostGIS geometries.
- **No tree dataset, annotation pipeline, or fine-tuning scripts** exist in the repository (`BLOCKED` for domain accuracy evaluation).
- **Temporal plantation verification** (distinguishing pre-existing trees, newly planted saplings, missed detections, dead/missing trees, and occluded regions across dates) is **NOT IMPLEMENTED**, and `VisionAnalysisJob` is disconnected from `TreeIdentity` and `MitigationAction`.

### Component Status Matrix

| Component | Assigned Status | Evidence Summary |
|---|---|---|
| Vision Microservice Scaffolding (`FastAPI`, `/analyze-evidence`, Apache-2.0) | **COMPLETE** | Runs on CUDA (`RTX 4050`), validates images, extracts EXIF, renders annotated PNGs |
| RT-DETR Model Loading & Inference API | **PARTIALLY IMPLEMENTED** | Loads `PekingU/rtdetr_r50vd`, runs inference, but uses generic COCO 80 classes |
| Tree Detection & Individual Tree Counting | **BROKEN** *(for ecological use)* | Zero `tree`/`sapling` classes in COCO; no NMS/duplicate-box suppression; inflates counts |
| SAM 2.1 Promptable Mask Inference | **PARTIALLY IMPLEMENTED** | Produces pixel area % from box prompts; discards masks and emits no polygons |
| Tree Crown Polygon & PostGIS Persistence | **NOT IMPLEMENTED** | No mask-to-polygon vectorization, no georeferencing, no `geometry(Polygon/MultiPolygon)` storage |
| Tree Training Dataset & Evaluation Pipeline | **BLOCKED** | Zero annotated tree/sapling datasets or training scripts in repo |
| Temporal Plantation Verification (Categories A–E) | **NOT IMPLEMENTED** | `TreeIdentity` exists manually; no cross-date image/orthomosaic matching or survival linking |
| Phase 7 Java Backend Integration (`VisionServiceClient`, `V8`) | **PARTIALLY IMPLEMENTED** | Stores `VisionAnalysisJob`, `VisionDetection`, `VisionSegmentationResult` for evidence photos; no `TreeIdentity` link |

---

## 2. RT-DETR Architecture and Implementation Status

- **Implementation (`ai/ritam-vision-service/app/models/rtdetr_detector.py`):** Uses Hugging Face `transformers` (`AutoImageProcessor`, `AutoModelForObjectDetection`) loading `PekingU/rtdetr_r50vd` (Apache-2.0). No AGPL-3.0 `ultralytics` package is used.
- **Pretrained Weights:** Standard COCO pretrained weights (`model_cache/models--PekingU--rtdetr_r50vd`). **Not fine-tuned** on trees, saplings, forest canopies, or aerial imagery.
- **Confidence Threshold:** Configurable via `VISION_CONFIDENCE_THRESHOLD` (default `0.35`, overridable per request).
- **Duplicate / Overlapping Crown Handling (`BROKEN`):**
  - `post_process_object_detection(outputs, threshold=conf, target_sizes=target_sizes)` is called **with zero NMS or IoU deduplication**.
  - Multiple decoder queries predicting different classes on the **exact same region** are all emitted, inflating `detection_count` and feeding duplicate prompts into SAM 2.1.
- **Vegetation Discrimination:** Cannot distinguish trees from shrubs, bushes, saplings, or ground vegetation (no forestry taxonomy).

---

## 3. Actual Pretrained Model Classes

Live inspection of `det._model.config.id2label` confirmed:
- **Total Classes:** `80` (standard COCO object classes: `person`, `bicycle`, `car`, ..., `cell phone`, `suitcase`, `traffic light`, etc.).
- **Tree/Plant-Like Classes:** **Only 1 class** — `58: "pottedplant"`.
- **Missing Required Classes:** `tree`, `sapling`, `seedling`, `shrub`, `bush`, `tree_stump`, `fallen_tree`, `plantation_row`, `bare_soil`, `dead_tree`.

---

## 4. Dataset and Annotation Audit

- **Tree Detection / Segmentation Datasets:** **None present** (`0` annotated tree images, `0` COCO/YOLO/Mask annotation files, `0` training/validation/test splits, `0` training scripts).
- *Note on `ai/skysplat-service/SkySplat/SkySplat-main-main/CreatDataset/`*: Verified to be an unrelated 3D Gaussian Splatting aerial height example (`JAX_Tile_068_XYZ_001.tif`), not a RITAM tree dataset.
- **Impact:** Fine-tuning, class-imbalance analysis, and ground-truth accuracy benchmarking are currently **BLOCKED** until an annotated dataset is curated.

---

## 5. RT-DETR + SAM 2.1 Live Inference Results

Executed `EvidenceAnalysisService.analyze_image(...)` on `frontend/src/assets/hero.png` (`343x361`) using `ai/ritam-vision-service/.venv` (`VISION_LOCAL_FILES_ONLY=true`, CUDA on `NVIDIA GeForce RTX 4050 Laptop GPU`):

- **RT-DETR Load:** `48,889 ms` (`cuda`), **Inference:** `794 ms`
- **SAM 2.1 Load:** `324 ms` (`cuda`), **Segmentation:** `236 ms`
- **Predicted Detections (`detection_count = 3`):**
  1. `cell phone` — confidence `0.7777` — `bbox_xyxy: [12.63, 6.06, 329.4, 360.52]`
  2. `suitcase` — confidence `0.6997` — `bbox_xyxy: [12.63, 6.06, 329.4, 360.52]`
  3. `traffic light` — confidence `0.3512` — `bbox_xyxy: [12.63, 6.06, 329.4, 360.52]`
- **SAM 2.1 Segments (`model_status = LOADED`, `total_segmented_area_pct = 13.54%`):**
  - `prompt_index 0, 1, 2` all segmented the **identical** mask (`16,760 px`, `13.54%`, `mask_source: SAM2_MASK`) due to duplicate identical boxes from RT-DETR.
- **Warnings Observed:**
  - `transformers`: `You are using a model of type sam2_video to instantiate a model of type sam2...`
  - `PIL.Image`: `Palette images with Transparency expressed in bytes should be converted to RGBA images` (when `hero.png` is opened via `Image.verify()`/`convert("RGB")`).

**Conclusion:** The pipeline **cannot** currently count individual trees; it emits un-deduplicated COCO object predictions on identical boxes.

---

## 6. Tree Segmentation Implementation Status

- **Architecture:** Promptable instance-style mask generation (`facebook/sam2.1-hiera-tiny`, Apache-2.0) driven by RT-DETR boxes (`Sam2Segmenter.segment_boxes`). It is **not** semantic tree segmentation, panoptic segmentation, or specialized tree-crown delineation.
- **Training Status:** Pretrained foundation weights only; not fine-tuned on overhead/field canopy crowns.
- **Mask Output & Polygon Gap (`NOT IMPLEMENTED`):**
  - `Sam2Segmenter` computes `area_pixels`, `area_pct`, and `union_mask`, then **discards the binary mask**.
  - No contour extraction (`cv2.findContours` / `rasterio.features.shapes`), no polygon simplification, no GeoJSON export, and no pixel-to-EPSG:4326 georeferencing exist.
- **Overlapping Crowns & Small Trees:** Dependent entirely on detector prompt boxes; overlapping canopies cannot be separated if RT-DETR merges or duplicates boxes.

---

## 7. Plantation Verification Feasibility (Categories A–E)

| Target Distinction | Current Capability | Status |
|---|---|---|
| **A. Pre-existing trees (before plantation)** | Not tracked automatically; only parcel-level Phase 3 NDVI baseline exists | **NOT IMPLEMENTED** |
| **B. Newly planted trees** | `TreeIdentity.plantationDate` is manual only; no automated imagery detection | **NOT IMPLEMENTED** |
| **C. Previously missed existing trees** | No cross-date object matching or detection uncertainty reconciliation | **NOT IMPLEMENTED** |
| **D. Planted trees that died/disappeared** | `TreeIdentity.survivalStatus` is manual only; no temporal tree-level matching | **NOT IMPLEMENTED** |
| **E. Unidentifiable (resolution/shadow/cloud/occlusion)** | Phase 5 tracks pixel cloud/valid-% at parcel level; Vision service has no occlusion/GSD gate | **PARTIALLY IMPLEMENTED** |

**Key Finding:** Temporal tree-level matching requires georeferenced multi-date orthomosaics (`t0` pre-plantation, `t1` post-plantation, `t2` survival), spatial alignment, Hungarian/IoU bipartite matching (`tree_id` tracking), and duplicate-match prevention — none of which exist yet.

---

## 8. Image Resolution Limitations

| Imagery Source | Ground Sampling Distance (GSD) | Individual Sapling (`0.3–1.0 m`) | Mature Crown (`3–8 m`) | Feasible RITAM Use |
|---|---|---|---|---|
| **Sentinel-2 (L2A)** | `10 m / px` (`100 m²/px`) | **Not Feasible** (< 0.01 px) | **Not Feasible** (0.1–0.6 px) | Parcel-scale NDVI baseline & vegetation change screening (Phases 3–5) |
| **High-Res Commercial Satellite** | `0.3–0.5 m / px` | **Not Feasible / Unreliable** | **Feasible** (`~20–200+ px`) | Mature canopy crown counting & large-tree loss screening |
| **Drone / UAV RGB Orthomosaic** | `1–5 cm / px` | **Feasible** (`~100–2,500+ px`) | **Feasible** (`~3,600+ px`) | Individual sapling detection, crown segmentation, and temporal survival matching |
| **Ground Field Photo (Mobile)** | Variable (perspective, un-georeferenced) | **Visual Spot-Check Only** | **Visual Spot-Check Only** | Ground evidence verification in Phase 7; **never** site-wide tree counts |

---

## 9. Accuracy Evaluation Availability

- **Current Status:** **Cannot compute empirical detection, segmentation, or counting metrics** because zero ground-truth tree/sapling annotations exist in the repository (`BLOCKED`).
- **Required Metrics Once Dataset Is Curated:**
  - **Detection:** Precision, Recall, F1, `mAP@50`, `mAP@50:95` (per class: `sapling`, `mature_tree`, `stump`, `dead_tree`).
  - **Segmentation:** Mask IoU, Dice coefficient, Mask AP, boundary F-score.
  - **Counting:** Mean Absolute Error (`MAE`), Root Mean Squared Error (`RMSE`), Count Error `%` across density strata (sparse vs dense canopy).

---

## 10. Backend Integration Status

Pipeline trace:
`Image Input` → `Preprocessing` (`open_and_validate_image`, EXIF) → `RT-DETR` → `SAM 2.1` → `Postprocessing` (annotated PNG, pixel area %) → `Tree Count` (**generic `detection_count` only**) → `Geospatial Output` (**MISSING**) → `Backend API` (`FieldVerificationController` → `VisionServiceClient`) → `DB Persistence` (`vision_analysis_jobs`, `vision_detections`, `vision_segmentation_results`).

- **Implemented:** `VisionServiceClient` sends image bytes to `:8095/analyze-evidence`; `FieldVerificationService.runVisionAnalysis` persists `VisionAnalysisJob`, `VisionDetection` (class, confidence, `bbox_xyxy`), `VisionSegmentationResult` (`area_pixels`, `area_pct`, `mask_source`), `model_id`, `processing_ms`, `annotated_storage_url`, and `scientific_disclaimer`.
- **Missing Contracts:**
  1. Drone/orthomosaic GeoTIFF ingestion with raster bounds/CRS for Vision inference.
  2. Mask polygon / GeoJSON return fields in `/analyze-evidence` and Java DTOs.
  3. Linkage from `VisionAnalysisJob` / `VisionDetection` to `TreeIdentity` and `MitigationAction` (`verifiedQuantity` / `survivingQuantity`).
  4. Temporal tree-matching entities (`t0`/`t1`/`t2` observation linkage).

---

## 11. Files and Components Involved

- **Python Vision Service:**
  - `ai/ritam-vision-service/app/config.py`
  - `ai/ritam-vision-service/app/main.py`
  - `ai/ritam-vision-service/app/models/rtdetr_detector.py`
  - `ai/ritam-vision-service/app/models/sam2_segmenter.py`
  - `ai/ritam-vision-service/app/services/evidence_analysis_service.py`
  - `ai/ritam-vision-service/app/services/image_processing_service.py`
  - `ai/ritam-vision-service/tests/test_vision_service.py`
- **Java Backend:**
  - `backend-java/src/main/java/com/ritam/integration/ai/VisionServiceClient.java`
  - `backend-java/src/main/java/com/ritam/field/service/FieldVerificationService.java`
  - `backend-java/src/main/java/com/ritam/field/controller/FieldVerificationController.java`
  - `backend-java/src/main/java/com/ritam/tree/entity/TreeIdentity.java`
  - `backend-java/src/main/java/com/ritam/tree/service/TreeService.java`
  - `backend-java/src/main/resources/db/migration/V8__phase7_field_verification_and_evidence_vault.sql`

---

## 12. Confirmed Root Causes

1. **Generic COCO Pretrained Weights (`rtdetr_detector.py`):** `PekingU/rtdetr_r50vd` only knows 80 COCO classes (`pottedplant` is the closest class); it has never been trained on forestry, sapling, or aerial tree imagery.
2. **Missing Duplicate/NMS Suppression (`rtdetr_detector.py`):** `post_process_object_detection` emits multiple class labels on identical bounding boxes, causing duplicate counts and redundant SAM 2.1 prompts.
3. **Discarded Segmentation Masks (`sam2_segmenter.py`):** `Sam2Segmenter` computes pixel totals from `masks[idx, 0]` and discards the masks without polygonization or georeferencing.
4. **No Annotated Tree Dataset:** Zero labeled ground-truth tree/sapling datasets or training scripts exist in the repo.
5. **No Orthomosaic / Temporal Matching Pipeline:** `VisionAnalysisJob` operates on un-georeferenced field photos and is disconnected from `TreeIdentity` and multi-date survival tracking.

---

## 13. Missing Functionality

1. Class-agnostic IoU / NMS deduplication in `rtdetr_detector.py`.
2. Annotated drone + field dataset curation (COCO JSON format) for `mature_tree`, `sapling`, `tree_stump`, `fallen_tree`, `dead_tree`.
3. Fine-tuning pipeline for `PekingU/rtdetr_r50vd` (Apache-2.0) + benchmark script (`mAP@50`, `mAP@50:95`, `MAE`, `RMSE`).
4. Mask-to-polygon vectorization (`rasterio.features.shapes` / `shapely`) + GeoTIFF affine transform into `EPSG:4326` GeoJSON polygons.
5. Temporal tree-matching engine (`t0` pre-plantation baseline vs `t1` post-plantation vs `t2` survival) distinguishing Categories A–E.
6. Backend link between verified vision/orthomosaic detections and `TreeIdentity` / `MitigationAction`.

---

## 14. Recommended Implementation Sequence (Prioritized)

| Priority | Task | Complexity | Dependencies |
|---|---|---|---|
| **P0** | Add class-agnostic IoU deduplication / NMS in `rtdetr_detector.py` + suppress `sam2_video` config mismatch | **Low** (1–2 days) | None |
| **P1** | Curate & annotate drone (`1–5 cm` GSD) + field photo dataset in COCO format (`sapling`, `mature_tree`, `stump`, `dead_tree`) | **High** (2–4 weeks) | Field/drone imagery acquisition |
| **P2** | Fine-tune `PekingU/rtdetr_r50vd` (Apache-2.0) on curated dataset & run `mAP`/`MAE`/`RMSE` evaluation | **Medium** (3–5 days) | P1 dataset |
| **P3** | Add SAM 2.1 mask-to-polygon vectorization + GeoTIFF affine transform (`EPSG:4326`) in `sam2_segmenter.py` & `ritam-vision-service` | **Medium** (3–4 days) | P0, P2 |
| **P4** | Add forward migration (`V13`) + Java DTOs for `VisionTreeCrown` (`Polygon, 4326`) & `TreeIdentity` linkage | **Medium** (3–4 days) | P3 |
| **P5** | Implement temporal cross-date tree matching (Categories A–E) with Hungarian/IoU spatial matching & uncertainty flags | **High** (1–2 weeks) | P4 + multi-date georeferenced orthomosaics |

---

## 15. Risks and Dependencies

- **Licensing Risk:** Must remain strictly Apache-2.0 / permissive (`PekingU/rtdetr_r50vd`, `facebook/sam2.1-hiera-tiny`); never reintroduce AGPL-3.0 `ultralytics`.
- **Imagery Resolution Dependency:** Automated sapling counting (`0.3–1.0 m`) is physically impossible on Sentinel-2 (`10 m` GSD); UAV/drone orthomosaics (`1–5 cm` GSD) are mandatory for plantation survival verification.
- **Overlapping Canopy Risk:** Dense tropical/mixed canopies require crown-level polygon separation and occlusion/uncertainty flags (`Category E`) rather than naive bounding-box counts.
- **Hardware Constraint:** Local `RTX 4050` (`6 GB` VRAM) handles inference (`~602 MB` VRAM) easily, but fine-tuning RT-DETR on large drone tiles will require tiled `640x640` / `1024x1024` patches and batch-size tuning (or cloud GPU training).
