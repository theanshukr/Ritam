# RITAM — Tree Model Training Guide

## 1. Model Stack (Apache-2.0)
- **Detector:** `PekingU/rtdetr_r50vd` (Hugging Face `AutoModelForObjectDetection`, Apache-2.0).
- **Segmenter:** `facebook/sam2.1-hiera-tiny` (retained as a class-agnostic promptable segmentation foundation model driven by RT-DETR boxes; does not require custom fine-tuning in Phase 1).
- **Model Registry:** `ai/ritam-vision-service/model_registry.json` tracks active detector/segmenter keys, versions, dataset versions, and evaluation metrics.

## 2. RTX 4050 (6 GB VRAM) Training Configuration
- `batch_size = 2`, `grad_accum = 4` (effective batch `8`)
- `img_size = 640x640` tiled orthomosaic patches
- `seed = 42` for reproducible runs
- CPU fallback supported automatically if `torch.cuda.is_available()` is `False`.

## 3. Running Smoke Test & Training
```powershell
cd ai\ritam-vision-service
$env:PYTHONPATH = "."
# Verify 5-class head replacement without dataset:
.\.venv\Scripts\python.exe training\train_rtdetr.py --smoke-test

# Once dataset is populated under ai/datasets/tree_detection:
.\.venv\Scripts\python.exe training\train_rtdetr.py --dataset-dir ..\datasets\tree_detection --epochs 30 --batch-size 2
```

## 4. Evaluation Metrics (`training/evaluate_tree_detector.py`)
- **Detection:** Precision, Recall, F1, `mAP@50`, `mAP@50:95`
- **Segmentation:** Mask `IoU`, `Dice`
- **Counting:** `MAE`, `RMSE`, `count_error_pct`
- Returns `BLOCKED_BY_DATASET` whenever ground truth is absent.
