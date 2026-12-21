# RITAM — Detectree2 Model Evaluation Report

**Date:** 2026-12-21  
**Evaluation Status:** **`UNVERIFIED` / `BLOCKED_BY_DATASET` (for Indian aerial imagery)**

---

## 1. Selected Model Candidate
- **Model Key:** `230103_randresize_full` (`PatBall1/detectree2`, MIT License; Mask R-CNN R-101-FPN via `detectron2`, Apache-2.0)
- **Upstream Training Domain:** Tropical multi-site closed-canopy (`Danum`, `Sepilok`, `Paracou`) with random-resize augmentation.
- **Runtime Status on Windows Python 3.12:** `detectron2` has no pre-built PyPI wheel for Windows Python 3.12 (`cl.exe` not in PATH), so `Detectree2Adapter` reports `DETECTREE2_UNAVAILABLE` at runtime unless deployed in a Linux/CUDA or MSVC-built environment with `.pth` weights.

## 2. Empirical Metrics
- **Available Indian Labelled Aerial Dataset:** `0` images.
- **Measured Precision / Recall / F1 / Crown IoU / Count MAE / Bias:** **Not measured (`BLOCKED_BY_DATASET`)** — no fabricated numbers are reported.
- **Algorithmic Pipeline Verification:** Verified via `test_tree_intelligence.py` using synthetic GeoTIFFs and a stubbed tile detector (`1` crown projected to `EPSG:4326`, cross-tile duplicate rejected, `1` persistent / `1` loss / `1` new growth matched).
