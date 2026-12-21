import statistics
import threading
import time
from typing import Any, Dict, List, Optional
from PIL import Image

from app.config import VisionSettings
from app.models.tree_taxonomy import COUNTABLE_TREE_CLASSES, is_tree_specific_class


def compute_iou_xyxy(a: List[float], b: List[float]) -> float:
    ax1, ay1, ax2, ay2 = a
    bx1, by1, bx2, by2 = b
    ix1, iy1 = max(ax1, bx1), max(ay1, by1)
    ix2, iy2 = min(ax2, bx2), min(ay2, by2)
    iw = max(0.0, ix2 - ix1)
    ih = max(0.0, iy2 - iy1)
    inter = iw * ih
    if inter <= 0.0:
        return 0.0
    area_a = max(0.0, ax2 - ax1) * max(0.0, ay2 - ay1)
    area_b = max(0.0, bx2 - bx1) * max(0.0, by2 - by1)
    union = area_a + area_b - inter
    return inter / union if union > 0.0 else 0.0


def postprocess_detections(
    raw_detections: List[Dict[str, Any]],
    image_width: int,
    image_height: int,
    conf_threshold: float = 0.35,
    iou_threshold: float = 0.50,
    class_agnostic: bool = True,
) -> Dict[str, Any]:
    """
    Clips coordinates to image bounds, normalizes boxes, filters by confidence,
    and applies deterministic class-agnostic or class-aware IoU NMS.
    """
    w = max(1, int(image_width))
    h = max(1, int(image_height))

    cleaned: List[Dict[str, Any]] = []
    for det in raw_detections:
        conf = float(det.get("confidence", 0.0))
        if conf < conf_threshold:
            continue
        box = det.get("bbox_xyxy") or []
        if len(box) != 4:
            continue
        x1 = max(0.0, min(float(w), float(box[0])))
        y1 = max(0.0, min(float(h), float(box[1])))
        x2 = max(0.0, min(float(w), float(box[2])))
        y2 = max(0.0, min(float(h), float(box[3])))
        if x2 <= x1 or y2 <= y1:
            continue
        cleaned.append({
            "class_id": det.get("class_id"),
            "class_name": str(det.get("class_name", "object")),
            "confidence": round(conf, 4),
            "bbox_xyxy": [round(x1, 2), round(y1, 2), round(x2, 2), round(y2, 2)],
            "bbox_norm": [
                round(x1 / w, 6),
                round(y1 / h, 6),
                round(x2 / w, 6),
                round(y2 / h, 6),
            ],
            "is_tree_class": is_tree_specific_class(str(det.get("class_name", ""))),
        })

    # Deterministic ordering: highest confidence first, then coordinates
    cleaned.sort(
        key=lambda d: (-d["confidence"], d["bbox_xyxy"][0], d["bbox_xyxy"][1], d["bbox_xyxy"][2], d["bbox_xyxy"][3])
    )

    kept: List[Dict[str, Any]] = []
    suppressed_count = 0
    for cand in cleaned:
        suppress = False
        for prev in kept:
            if not class_agnostic and prev["class_name"] != cand["class_name"]:
                continue
            if compute_iou_xyxy(prev["bbox_xyxy"], cand["bbox_xyxy"]) >= iou_threshold:
                suppress = True
                break
        if suppress:
            suppressed_count += 1
        else:
            cand["detection_id"] = f"det-{len(kept)}"
            kept.append(cand)

    return {
        "detections": kept,
        "suppressed_duplicates": suppressed_count,
    }


def summarize_counts(detections: List[Dict[str, Any]], model_mode: str) -> Dict[str, Any]:
    count_by_class: Dict[str, int] = {}
    confidences: List[float] = []
    tree_count = 0
    for d in detections:
        cls = d["class_name"]
        count_by_class[cls] = count_by_class.get(cls, 0) + 1
        confidences.append(float(d["confidence"]))
        if model_mode == "TREE_SPECIFIC" and cls.lower() in COUNTABLE_TREE_CLASSES:
            tree_count += 1

    conf_dist = {
        "min": round(min(confidences), 4) if confidences else None,
        "max": round(max(confidences), 4) if confidences else None,
        "mean": round(statistics.mean(confidences), 4) if confidences else None,
        "median": round(statistics.median(confidences), 4) if confidences else None,
    }
    uncertainty = (
        "HIGH_UNCERTAINTY_COCO_WEIGHTS"
        if model_mode != "TREE_SPECIFIC"
        else ("LOW_CONFIDENCE_DETECTIONS" if conf_dist["mean"] is not None and conf_dist["mean"] < 0.55 else "STANDARD_MODEL_UNCERTAINTY")
    )
    return {
        "total_detected_objects": len(detections),
        "tree_count": tree_count,
        "count_by_class": count_by_class,
        "confidence_distribution": conf_dist,
        "uncertainty_indicator": uncertainty,
    }


class ApacheObjectDetector:
    """
    Permissively licensed (Apache-2.0) object detector using RT-DETR via Hugging Face transformers.
    No AGPL-3.0 packages (such as ultralytics) are used.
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
            "model_id": self.settings.detector_model_id,
            "model_version": self.settings.detector_version,
            "model_mode": self.settings.detector_mode,
            "license": self.settings.detector_license,
            "loaded": self._loaded,
            "device": self._device,
            "iou_threshold": self.settings.iou_threshold,
            "class_agnostic_nms": self.settings.class_agnostic_nms,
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
                from transformers import AutoImageProcessor, AutoModelForObjectDetection

                self._device = "cuda" if (torch.cuda.is_available() and self.settings.device_preference != "cpu") else "cpu"
                self._processor = AutoImageProcessor.from_pretrained(
                    self.settings.detector_model_id,
                    cache_dir=self.settings.model_cache_dir,
                    local_files_only=self.settings.local_files_only,
                )
                self._model = AutoModelForObjectDetection.from_pretrained(
                    self.settings.detector_model_id,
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

    def detect(
        self,
        image: Image.Image,
        threshold: Optional[float] = None,
        iou_threshold: Optional[float] = None,
        class_agnostic_nms: Optional[bool] = None,
    ) -> Dict[str, Any]:
        t0 = time.perf_counter()
        conf = threshold if threshold is not None else self.settings.confidence_threshold
        iou_thr = iou_threshold if iou_threshold is not None else self.settings.iou_threshold
        agnostic = class_agnostic_nms if class_agnostic_nms is not None else self.settings.class_agnostic_nms

        if not self.ensure_loaded():
            return {
                "model_id": self.settings.detector_model_id,
                "model_version": self.settings.detector_version,
                "model_mode": self.settings.detector_mode,
                "license": self.settings.detector_license,
                "model_status": "UNAVAILABLE_FALLBACK",
                "error": self._load_error,
                "image_dimensions": {"width": image.width, "height": image.height},
                "detections": [],
                "detection_count": 0,
                "total_detected_objects": 0,
                "tree_count": 0,
                "count_by_class": {},
                "confidence_distribution": {"min": None, "max": None, "mean": None, "median": None},
                "suppressed_duplicates": 0,
                "uncertainty_indicator": "MODEL_UNAVAILABLE",
                "scientific_note": "Image-level detection count does not represent total project site tree count.",
                "processing_ms": int((time.perf_counter() - t0) * 1000),
            }

        import torch

        inputs = self._processor(images=image, return_tensors="pt").to(self._device)
        with torch.no_grad():
            outputs = self._model(**inputs)

        target_sizes = torch.tensor([image.size[::-1]], device=self._device)
        results = self._processor.post_process_object_detection(outputs, threshold=conf, target_sizes=target_sizes)[0]

        raw_dets: List[Dict[str, Any]] = []
        for score, label, box in zip(results["scores"], results["labels"], results["boxes"]):
            cls_id = int(label.item())
            label_name = self._model.config.id2label.get(cls_id, str(cls_id))
            raw_dets.append({
                "class_id": cls_id,
                "class_name": label_name,
                "confidence": float(score.item()),
                "bbox_xyxy": [float(v) for v in box.tolist()],
            })

        pp = postprocess_detections(
            raw_dets,
            image_width=image.width,
            image_height=image.height,
            conf_threshold=conf,
            iou_threshold=iou_thr,
            class_agnostic=agnostic,
        )
        detections = pp["detections"]
        counts = summarize_counts(detections, self.settings.detector_mode)

        return {
            "model_id": self.settings.detector_model_id,
            "model_version": self.settings.detector_version,
            "model_mode": self.settings.detector_mode,
            "license": self.settings.detector_license,
            "model_status": "LOADED",
            "image_dimensions": {"width": image.width, "height": image.height},
            "detections": detections,
            "detection_count": len(detections),
            "suppressed_duplicates": pp["suppressed_duplicates"],
            **counts,
            "scientific_note": (
                "Generic COCO pretrained weights do not detect forest/sapling classes; "
                "image-level detection count does not represent total project site tree count."
                if self.settings.detector_mode != "TREE_SPECIFIC"
                else "Image-level tree count reflects deduplicated detections in this image only."
            ),
            "processing_ms": int((time.perf_counter() - t0) * 1000),
        }
