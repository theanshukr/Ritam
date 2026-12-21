import os
from dataclasses import dataclass


@dataclass
class VisionSettings:
    service_version: str = "1.1.0"
    detector_model_id: str = os.getenv("VISION_DETECTOR_MODEL_ID", "PekingU/rtdetr_r50vd")
    detector_version: str = os.getenv("VISION_DETECTOR_VERSION", "coco-pretrained-1.0")
    detector_license: str = "Apache-2.0"
    detector_mode: str = os.getenv("VISION_DETECTOR_MODE", "COCO_PRETRAINED")
    sam2_model_id: str = os.getenv("VISION_SAM2_MODEL_ID", "facebook/sam2.1-hiera-tiny")
    sam2_version: str = os.getenv("VISION_SAM2_VERSION", "sam2.1-1.0")
    sam2_license: str = "Apache-2.0"
    model_cache_dir: str = os.getenv("VISION_MODEL_CACHE_DIR", "./model_cache")
    model_registry_path: str = os.getenv("VISION_MODEL_REGISTRY_PATH", "./model_registry.json")
    device_preference: str = os.getenv("VISION_DEVICE", "auto")
    confidence_threshold: float = float(os.getenv("VISION_CONFIDENCE_THRESHOLD", "0.35"))
    iou_threshold: float = float(os.getenv("VISION_IOU_THRESHOLD", "0.50"))
    class_agnostic_nms: bool = os.getenv("VISION_CLASS_AGNOSTIC_NMS", "true").lower() == "true"
    min_mask_area_pixels: int = int(os.getenv("VISION_MIN_MASK_AREA_PIXELS", "16"))
    mask_dedup_iou_threshold: float = float(os.getenv("VISION_MASK_DEDUP_IOU", "0.75"))
    local_files_only: bool = os.getenv("VISION_LOCAL_FILES_ONLY", "false").lower() == "true"


def get_settings() -> VisionSettings:
    return VisionSettings()
