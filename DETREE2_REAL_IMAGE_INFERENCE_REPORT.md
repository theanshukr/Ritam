# Detectree2 Real Image Inference Report

**Date:** 2026-12-21  
**Native Inference Status:** **BLOCKED**  
**Empirical Accuracy Status:** **UNVERIFIED**

---

## 1. Executive Summary

Live Detectree2 model loading, CUDA crown inference, and empirical accuracy measurement (Precision, Recall, F1, Crown IoU, Count MAE, FP/FN rates) **could not be executed** on this host because:

1. **Runtime Blocker:** `detectron2` / `detectree2` native execution is **BLOCKED** on Windows Python 3.12 without WSL2 or Docker (see `DETREE2_NATIVE_RUNTIME_VALIDATION.md`).
2. **Dataset Blocker:** No georeferenced, ground-truth-annotated Indian aerial or UAV/drone tree crown dataset is present in the RITAM repository.

No synthetic or mocked crown detections, masks, or accuracy numbers were generated.

---

## 2. Repository Imagery Inspection

A recursive scan for `.tif` imagery across the repository found sample tiles only under `ai/skysplat-service/SkySplat/SkySplat-main-main/CreatDataset/example/input2048/test/`:
- `image/0/JAX_Tile_068_RGB_001.tif` .. `003.tif`
- `height/0/JAX_Tile_068_XYZ_001.tif` .. `003.tif`

Direct inspection of `JAX_Tile_068_RGB_001.tif` using `rasterio` and `tree_intelligence.image_validator.validate_imagery_bytes` yielded:

```text
CRS: None
Shape: 2048 x 2048 bands: 3 dtype: ('uint8', 'uint8', 'uint8')
Transform: | 1.00, 0.00, 0.00|
           | 0.00, 1.00, 0.00|
           | 0.00, 0.00, 1.00|
Bounds: BoundingBox(left=0.0, bottom=2048.0, right=2048.0, top=0.0)
NoData: None
Validator: {
  'eligible_for_detectree2': False,
  'routing_target': 'REJECTED',
  'quality_status': 'INVALID_GEOREFERENCING',
  'reason': 'Raster lacks CRS or affine geotransform; cannot perform georeferenced crown verification.'
}
```

### Key Finding
Even the existing sample `.tif` files in `ai/skysplat-service` are **non-georeferenced image tiles** (identity transform, `CRS: None`) from the Jacksonville (`JAX`) SkySplat example dataset, not georeferenced Indian aerial/drone imagery. RITAM's `validate_imagery_bytes` gatekeeper correctly rejected `JAX_Tile_068_RGB_001.tif` rather than allowing unreferenced pixel coordinates into PostGIS.

---

## 3. Model Loading & Inference Checklist

| Verification Item | Status | Notes |
| :--- | :--- | :--- |
| Checkpoint download (`230103_randresize_full.pth` / `250312_flexi.pth`) | **NOT EXECUTED (BLOCKED)** | Deferred until WSL2/Docker runtime is available so checkpoints are not pulled into an unusable Windows Python 3.12 env. |
| Model loading (`detectree2` + `detectron2`) | **BLOCKED** | `detectron2` unavailable on Windows Python 3.12.10. |
| CUDA inference on RTX 4050 (`6141 MiB`) | **BLOCKED** | PyTorch CUDA works (`torch 2.7.1+cu118`), but `detectron2` ops cannot load. |
| Crown detection & mask polygonization | **UNVERIFIED (LIVE)** | Polygonization/geodesic area logic verified via synthetic unit test (`test_tiling_projection_dedup_and_temporal_matching`), not live Detectree2 output. |
| PostGIS crown persistence | **VERIFIED (SCHEMA/API)** | Flyway `V1`–`V14` and `PostgresPostGisIntegrationTest` previously passed against PG 18.6 + PostGIS 3.7.0, but not yet populated with real Detectree2 crowns. |

---

## 4. Empirical Accuracy Metrics

| Metric | Value | Status |
| :--- | :--- | :--- |
| Precision | N/A | **UNVERIFIED** (Blocked on native runtime + Indian labelled dataset) |
| Recall | N/A | **UNVERIFIED** |
| F1 Score | N/A | **UNVERIFIED** |
| Crown Segmentation IoU | N/A | **UNVERIFIED** |
| Count MAE | N/A | **UNVERIFIED** |
| False-Positive Rate | N/A | **UNVERIFIED** |
| False-Negative Rate | N/A | **UNVERIFIED** |

---

## 5. Required Actions to Unblock

1. Provision the isolated **WSL2 Ubuntu 22.04 + CUDA** or **Docker + NVIDIA Container Toolkit** environment documented in `DETREE2_NATIVE_RUNTIME_VALIDATION.md`.
2. Supply at least one **georeferenced RGB aerial/drone GeoTIFF** (`<= 0.25 m/px` GSD, valid CRS & affine transform) over an Indian project/plantation site, plus manual ground-truth crown polygons for a representative subset to compute Precision, Recall, F1, IoU, and Count MAE.
