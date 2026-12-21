import os
import threading
import time
from typing import Any, Dict, List, Optional
import numpy as np


DETECTREE2_MODEL_CATALOG: Dict[str, Dict[str, Any]] = {
    "230103_randresize_full": {
        "model_name": "detectree2-230103_randresize_full",
        "version": "230103_randresize_full",
        "architecture": "Mask R-CNN R-101-FPN (Detectree2 / Detectron2)",
        "license": "MIT (detectree2) / Apache-2.0 (detectron2)",
        "domain": "Tropical multi-site closed-canopy (Danum, Sepilok, Paracou)",
        "default_checkpoint": "./model_cache/detectree2/230103_randresize_full.pth",
        "indian_calibration_status": "UNVALIDATED_ON_INDIAN_IMAGERY",
    },
    "urban_trees_Cambridge20230630": {
        "model_name": "detectree2-urban_trees_Cambridge20230630",
        "version": "urban_trees_Cambridge20230630",
        "architecture": "Mask R-CNN R-101-FPN (Detectree2 / Detectron2)",
        "license": "MIT (detectree2) / Apache-2.0 (detectron2)",
        "domain": "Temperate urban trees (Cambridge, UK)",
        "default_checkpoint": "./model_cache/detectree2/urban_trees_Cambridge20230630.pth",
        "indian_calibration_status": "UNVALIDATED_ON_INDIAN_IMAGERY",
    },
}


class Detectree2Adapter:
    """
    Lazy, memory-guarded adapter for PatBall1/detectree2 (Mask R-CNN).
    Reports honest runtime status if detectron2 / checkpoint weights are unavailable on Windows Python 3.12.
    """

    def __init__(self, model_key: str = "230103_randresize_full", checkpoint_path: Optional[str] = None):
        self.model_key = model_key
        meta = DETECTREE2_MODEL_CATALOG.get(model_key, DETECTREE2_MODEL_CATALOG["230103_randresize_full"])
        self.meta = meta
        self.checkpoint_path = checkpoint_path or os.getenv("DETECTREE2_WEIGHTS_PATH", meta["default_checkpoint"])
        self._lock = threading.Lock()
        self._predictor = None
        self._loaded = False
        self._backend = "UNINITIALIZED"
        self._load_error: Optional[str] = None

    @property
    def status(self) -> Dict[str, Any]:
        return {
            "model_key": self.model_key,
            "model_name": self.meta["model_name"],
            "model_version": self.meta["version"],
            "architecture": self.meta["architecture"],
            "license": self.meta["license"],
            "loaded": self._loaded,
            "backend": self._backend,
            "checkpoint_path": self.checkpoint_path,
            "checkpoint_exists": os.path.exists(self.checkpoint_path),
            "indian_calibration_status": self.meta["indian_calibration_status"],
            "error": self._load_error,
        }

    def ensure_loaded(self) -> bool:
        if self._loaded:
            return True
        with self._lock:
            if self._loaded:
                return True
            try:
                import detectron2  # noqa: F401
                import detectree2  # noqa: F401
                from detectron2.config import get_cfg
                from detectron2.engine import DefaultPredictor
                from detectron2 import model_zoo
                import torch

                if not os.path.exists(self.checkpoint_path):
                    self._backend = "DETECTREE2_INSTALLED_MISSING_WEIGHTS"
                    self._load_error = f"Detectree2 checkpoint not found at {self.checkpoint_path}"
                    return False

                cfg = get_cfg()
                cfg.merge_from_file(model_zoo.get_config_file("COCO-InstanceSegmentation/mask_rcnn_R_101_FPN_3x.yaml"))
                cfg.MODEL.WEIGHTS = self.checkpoint_path
                cfg.MODEL.ROI_HEADS.NUM_CLASSES = 1
                cfg.MODEL.DEVICE = "cuda" if torch.cuda.is_available() else "cpu"
                self._predictor = DefaultPredictor(cfg)
                self._backend = f"DETECTREE2_NATIVE ({cfg.MODEL.DEVICE})"
                self._loaded = True
                self._load_error = None
                return True
            except Exception as exc:
                self._backend = "DETECTREE2_UNAVAILABLE"
                self._load_error = f"Detectree2/Detectron2 runtime unavailable: {exc}"
                return False

    def unload(self) -> None:
        with self._lock:
            self._predictor = None
            self._loaded = False
            try:
                import torch
                if torch.cuda.is_available():
                    torch.cuda.empty_cache()
            except Exception:
                pass

    def predict_tile(self, rgb_tile: np.ndarray, confidence_threshold: float = 0.35) -> Dict[str, Any]:
        t0 = time.perf_counter()
        if not self.ensure_loaded():
            return {
                "model_status": "DETECTREE2_UNAVAILABLE",
                "error": self._load_error,
                "detections": [],
                "processing_ms": int((time.perf_counter() - t0) * 1000),
            }

        # Detectron2 expects BGR uint8
        bgr = rgb_tile[:, :, ::-1].copy()
        outputs = self._predictor(bgr)
        instances = outputs["instances"].to("cpu")
        boxes = instances.pred_boxes.tensor.numpy() if instances.has("pred_boxes") else np.zeros((0, 4))
        scores = instances.scores.numpy() if instances.has("scores") else np.zeros((0,))
        masks = instances.pred_masks.numpy() if instances.has("pred_masks") else np.zeros((0, rgb_tile.shape[0], rgb_tile.shape[1]), dtype=bool)

        dets: List[Dict[str, Any]] = []
        for idx in range(len(scores)):
            sc = float(scores[idx])
            if sc < confidence_threshold:
                continue
            dets.append({
                "label": "detected_tree_crown",
                "confidence": round(sc, 4),
                "bbox_tile_xyxy": [round(float(v), 2) for v in boxes[idx].tolist()],
                "mask": masks[idx].astype(bool),
            })

        return {
            "model_status": "LOADED",
            "detections": dets,
            "processing_ms": int((time.perf_counter() - t0) * 1000),
        }
