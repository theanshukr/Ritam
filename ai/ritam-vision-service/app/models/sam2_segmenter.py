import threading
import time
from typing import Any, Dict, List, Optional, Tuple
import numpy as np
from PIL import Image
from scipy import ndimage

from app.config import VisionSettings


def compute_mask_iou(mask_a: np.ndarray, mask_b: np.ndarray) -> float:
    inter = int(np.logical_and(mask_a, mask_b).sum())
    if inter == 0:
        return 0.0
    union = int(np.logical_or(mask_a, mask_b).sum())
    return inter / union if union > 0 else 0.0


def clean_binary_mask(mask: np.ndarray, min_area_pixels: int = 16) -> Tuple[np.ndarray, int]:
    """Removes tiny isolated speckles via connected-component filtering while preserving crown shape."""
    labeled, num_features = ndimage.label(mask.astype(np.uint8))
    if num_features == 0:
        return np.zeros_like(mask, dtype=bool), 0
    sizes = ndimage.sum(mask, labeled, range(1, num_features + 1))
    keep = np.zeros_like(mask, dtype=bool)
    kept_components = 0
    for comp_idx, sz in enumerate(sizes, start=1):
        if sz >= min_area_pixels:
            keep |= (labeled == comp_idx)
            kept_components += 1
    return keep, kept_components


class Sam2Segmenter:
    """
    Meta SAM 2.1 (Apache-2.0) promptable segmentation wrapper.
    Accepts bounding-box prompts from the object detector or manual reviewer prompts.
    SAM 2 is a segmentation model, not an environmental species/health classifier.
    """

    def __init__(self, settings: VisionSettings):
        self.settings = settings
        self._lock = threading.Lock()
        self._model = None
        self._processor = None
        self._device = "cpu"
        self._loaded = False
        self._load_error: Optional[str] = None

    @property
    def status(self) -> Dict[str, Any]:
        return {
            "model_id": self.settings.sam2_model_id,
            "model_version": self.settings.sam2_version,
            "license": self.settings.sam2_license,
            "loaded": self._loaded,
            "device": self._device,
            "error": self._load_error,
        }

    def ensure_loaded(self) -> bool:
        if self._loaded:
            return True
        with self._lock:
            if self._loaded:
                return True
            try:
                import torch
                from transformers import Sam2Model, Sam2Processor

                self._device = "cuda" if (torch.cuda.is_available() and self.settings.device_preference != "cpu") else "cpu"
                self._processor = Sam2Processor.from_pretrained(
                    self.settings.sam2_model_id,
                    cache_dir=self.settings.model_cache_dir,
                    local_files_only=self.settings.local_files_only,
                )
                self._model = Sam2Model.from_pretrained(
                    self.settings.sam2_model_id,
                    cache_dir=self.settings.model_cache_dir,
                    local_files_only=self.settings.local_files_only,
                ).to(self._device)
                self._model.eval()
                self._loaded = True
                self._load_error = None
                return True
            except Exception as exc:
                self._load_error = str(exc)
                return False

    def segment_boxes(
        self,
        image: Image.Image,
        boxes_xyxy: List[List[float]],
        detection_ids: Optional[List[str]] = None,
        return_masks: bool = False,
    ) -> Dict[str, Any]:
        t0 = time.perf_counter()
        if not boxes_xyxy:
            return {
                "model_id": self.settings.sam2_model_id,
                "model_version": self.settings.sam2_version,
                "license": self.settings.sam2_license,
                "model_status": "SKIPPED_NO_PROMPTS",
                "mask_dimensions": {"width": image.width, "height": image.height},
                "segments": [],
                "total_segmented_area_pct": 0.0,
                "suppressed_duplicate_masks": 0,
                "filtered_small_masks": 0,
                "processing_ms": int((time.perf_counter() - t0) * 1000),
                **({"_binary_masks": []} if return_masks else {}),
            }

        w, h = image.size
        img_area = max(1, w * h)

        if not self.ensure_loaded():
            fallback_segments = []
            fallback_masks = []
            union_mask = np.zeros((h, w), dtype=bool)
            for idx, b in enumerate(boxes_xyxy):
                x1, y1, x2, y2 = [int(round(v)) for v in b]
                x1, y1 = max(0, x1), max(0, y1)
                x2, y2 = min(w, x2), min(h, y2)
                m = np.zeros((h, w), dtype=bool)
                if x2 > x1 and y2 > y1:
                    m[y1:y2, x1:x2] = True
                area_px = int(m.sum())
                if area_px < self.settings.min_mask_area_pixels:
                    continue
                union_mask |= m
                fallback_masks.append(m)
                fallback_segments.append({
                    "segmentation_id": f"seg-{len(fallback_segments)}",
                    "detection_id": detection_ids[idx] if detection_ids and idx < len(detection_ids) else None,
                    "prompt_index": idx,
                    "bbox_xyxy": b,
                    "mask_dimensions": {"width": w, "height": h},
                    "area_pixels": area_px,
                    "area_pct": round(area_px * 100.0 / img_area, 2),
                    "connected_components": 1,
                    "mask_quality": "BBOX_FALLBACK_ONLY",
                    "mask_source": "BBOX_FALLBACK",
                })
            return {
                "model_id": self.settings.sam2_model_id,
                "model_version": self.settings.sam2_version,
                "license": self.settings.sam2_license,
                "model_status": "UNAVAILABLE_FALLBACK",
                "error": self._load_error,
                "mask_dimensions": {"width": w, "height": h},
                "segments": fallback_segments,
                "total_segmented_area_pct": round(float(union_mask.sum() * 100.0 / img_area), 2),
                "suppressed_duplicate_masks": 0,
                "filtered_small_masks": 0,
                "processing_ms": int((time.perf_counter() - t0) * 1000),
                **({"_binary_masks": fallback_masks} if return_masks else {}),
            }

        import torch

        inputs = self._processor(images=image, input_boxes=[boxes_xyxy], return_tensors="pt").to(self._device)
        with torch.no_grad():
            outputs = self._model(**inputs)

        masks = self._processor.post_process_masks(
            outputs.pred_masks.cpu(), inputs["original_sizes"]
        )[0]

        segments = []
        kept_masks: List[np.ndarray] = []
        union_mask = np.zeros((h, w), dtype=bool)
        suppressed_dups = 0
        filtered_small = 0

        for idx in range(min(len(boxes_xyxy), masks.shape[0])):
            raw_m = masks[idx, 0].numpy() > 0
            cleaned_m, comp_count = clean_binary_mask(raw_m, min_area_pixels=self.settings.min_mask_area_pixels)
            area_px = int(cleaned_m.sum())
            if area_px < self.settings.min_mask_area_pixels:
                filtered_small += 1
                continue

            if any(compute_mask_iou(prev_m, cleaned_m) >= self.settings.mask_dedup_iou_threshold for prev_m in kept_masks):
                suppressed_dups += 1
                continue

            kept_masks.append(cleaned_m)
            union_mask |= cleaned_m
            segments.append({
                "segmentation_id": f"seg-{len(segments)}",
                "detection_id": detection_ids[idx] if detection_ids and idx < len(detection_ids) else None,
                "prompt_index": idx,
                "bbox_xyxy": boxes_xyxy[idx],
                "mask_dimensions": {"width": w, "height": h},
                "area_pixels": area_px,
                "area_pct": round(area_px * 100.0 / img_area, 2),
                "connected_components": comp_count,
                "mask_quality": "VALID_SAM2_MASK",
                "mask_source": "SAM2_MASK",
            })

        return {
            "model_id": self.settings.sam2_model_id,
            "model_version": self.settings.sam2_version,
            "license": self.settings.sam2_license,
            "model_status": "LOADED",
            "mask_dimensions": {"width": w, "height": h},
            "segments": segments,
            "total_segmented_area_pct": round(float(union_mask.sum() * 100.0 / img_area), 2),
            "suppressed_duplicate_masks": suppressed_dups,
            "filtered_small_masks": filtered_small,
            "processing_ms": int((time.perf_counter() - t0) * 1000),
            **({"_binary_masks": kept_masks} if return_masks else {}),
        }
