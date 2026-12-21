# RITAM — Tree Dataset & Annotation Guide

## 1. Directory Layout
- `ai/datasets/tree_detection/` (`images/{train,validation,test}`, `annotations/{train,validation,test}`, `dataset.yaml`, `class_mapping.json`)
- `ai/datasets/tree_segmentation/` (COCO polygon / RLE masks)

## 2. Canonical 5-Class Taxonomy
| ID | Class Name | Countable as Living Tree | Definition |
|---|---|---|---|
| `0` | `sapling` | Yes | Young/planted tree (`< 1.5 m` crown) or staked/guarded sapling |
| `1` | `mature_tree` | Yes | Established living tree (`>= 1.5 m` crown) |
| `2` | `tree_stump` | No | Cut tree base remaining after felling |
| `3` | `fallen_tree` | No | Uprooted or felled trunk on ground |
| `4` | `dead_tree` | No | Standing dead snag lacking live foliage in growing season |

## 3. Imagery & GSD Guidelines
- **Individual Sapling Verification:** Requires `1–5 cm/px` UAV/drone RGB orthomosaics.
- **Mature Canopy Screening:** `0.3–0.5 m/px` commercial satellite imagery.
- **Sentinel-2 (`10 m/px`):** **Not suitable** for individual tree/sapling annotation.

## 4. Anti-Leakage & Conversion Tooling
- Split strictly by `site_id` / `orthomosaic_tile_id` (`check_no_site_leakage` in `training/dataset_utils.py`).
- Convert YOLO labels to COCO JSON via `convert_yolo_to_coco(...)` and validate via `validate_coco_dataset(...)`.
