# RITAM — Model Licenses and Attribution

This document records the exact models, checkpoints, sources, and licenses used in RITAM Phases 1–8. (Not legal advice.)

| Component | Model / Package | Source | License | Usage in RITAM |
|---|---|---|---|---|
| **Document & Advisory AI** | `Qwen/Qwen3-VL-2B-Instruct` | Hugging Face (`ai/ritam-doc-ai`) | Apache-2.0 | Document extraction (Phase 1), Change/Risk advisory summaries (Phases 5–6) |
| **OCR** | PaddleOCR PP-OCRv5 | PaddlePaddle (`ocr-service`) | Apache-2.0 | Scanned PDF page text extraction |
| **Object Detection** | `PekingU/rtdetr_r50vd` (`transformers`) | Hugging Face (`ai/ritam-vision-service`) | Apache-2.0 | Field photo object detection (Phase 7). Selected explicitly instead of Ultralytics YOLO (`AGPL-3.0`) to keep RITAM's proprietary/private codebase free of AGPL-3.0 copyleft obligations. |
| **Segmentation** | `facebook/sam2.1-hiera-tiny` | Meta SAM 2 (`ai/ritam-vision-service`) | Apache-2.0 | Promptable mask segmentation from detector bounding boxes (Phase 7) |

> **Ultralytics YOLO Exclusion Note:** `ultralytics` (AGPL-3.0) was intentionally **not** integrated into RITAM because RITAM is a private/proprietary repository without an Ultralytics Enterprise license.
