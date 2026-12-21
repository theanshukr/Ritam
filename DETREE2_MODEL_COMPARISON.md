# Detectree2 Model Comparison (`230103_randresize_full` vs `250312_flexi`)

**Date:** 2026-12-21  
**Source:** `PatBall1/detectree2` (University of Cambridge, Forest Ecology and Conservation Group) & Zenodo Model Garden  
**Validation Status on Indian Imagery:** **UNVERIFIED**

---

## 1. Side-by-Side Comparison

| Attribute | `230103_randresize_full` (`230103_randresize_full.pth`) | `250312_flexi` (`250312_flexi.pth`) |
| :--- | :--- | :--- |
| **Release Date** | January 2023 | March 2025 |
| **Architecture** | Mask R-CNN (`detectron2` / PyTorch) | Mask R-CNN (`detectron2` / PyTorch) |
| **Training Geography / Biome** | Multi-site tropical closed-canopy forests (`Danum`, `Sepilok`, `Paracou`) | Combined **closed-canopy forest systems + urban/mixed environments** |
| **Training Augmentation** | Random-resize (`randresize`), full 360-degree rotations, lighting/brightness/contrast/saturation augmentations | Multi-domain generalized training across forest and urban/non-forest landscapes |
| **Imagery Characteristics** | High-resolution RGB aerial / UAV orthomosaics | High-resolution RGB aerial / UAV orthomosaics |
| **Primary Strength** | Scale transferability across dense tropical closed-canopy crowns | Lower false-positive rate in non-forested, peri-urban, or mixed land-use areas while retaining closed-canopy segmentation |
| **Primary Limitation** | Higher risk of false positives on non-forest structures/shrubs in sparse or urban-adjacent sites | Slightly less specialized than single-biome closed-canopy models for pure dense tropical forest |
| **Software / Model Compatibility** | Requires `detectree2` + `detectron2` + PyTorch + GDAL/Rasterio (`<= 0.25 m/px` GSD per RITAM `image_validator.py`) | Requires `detectree2` + `detectron2` + PyTorch + GDAL/Rasterio (`<= 0.25 m/px` GSD per RITAM `image_validator.py`) |
| **Licensing** | `detectree2` package: **MIT**; `detectron2`: **Apache-2.0** (Model Zoo weights typically CC BY-SA 3.0; verify exact Zenodo record metadata before commercial redistribution) | `detectree2` package: **MIT**; `detectron2`: **Apache-2.0** (Model Zoo weights typically CC BY-SA 3.0; verify exact Zenodo record metadata before commercial redistribution) |

---

## 2. Suitability for RITAM Infrastructure & Compliance Workflows

RITAM monitors environmental clearance obligations across infrastructure corridors (highways, industrial parks, mines, urban-edge developments, and compensatory plantation sites) rather than exclusively undisturbed tropical rainforests.

- **`250312_flexi` (Recommended Initial Candidate):** Because infrastructure project boundaries frequently contain bare soil, roads, buildings, shadows, and sparse/scattered trees alongside plantation plots, `250312_flexi` is better aligned with RITAM's mixed/peri-urban landscape profile and should reduce false-positive crown detections on non-vegetation features.
- **`230103_randresize_full` (Secondary Baseline):** Useful as a closed-canopy benchmark when evaluating dense forest fringes or mature compensatory afforestation blocks.

---

## 3. Critical Domain Disclaimer (Indian Imagery)

**Neither `230103_randresize_full` nor `250312_flexi` is validated on Indian aerial or UAV imagery.**

Indian environmental compliance sites span distinct biomes—including dry deciduous forests, semi-arid scrub, agroforestry, coastal mangroves, and young saplings in compensatory plantations—that differ substantially in crown morphology, spacing, background soil reflectance, and seasonal phenology from the tropical (`Danum`/`Sepilok`/`Paracou`) and temperate/urban datasets used to train these checkpoints.

Accordingly:
1. Neither model should be treated as compliance-grade on Indian sites without empirical evaluation (Precision, Recall, F1, Crown IoU, Count MAE) on local georeferenced imagery.
2. Fine-tuning on annotated Indian UAV orthomosaics (especially for young plantation saplings vs mature trees) is strongly recommended once the Linux/WSL2 `detectron2` runtime is operational.
