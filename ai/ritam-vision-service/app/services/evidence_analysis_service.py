import threading
import uuid
from typing import Any, Dict, List, Optional

from app.models.rtdetr_detector import ApacheObjectDetector
from app.models.sam2_segmenter import Sam2Segmenter
from app.services.geospatial_polygon_service import extract_georef_and_preview, mask_to_epsg4326_geojson
from app.services.image_processing_service import (
    extract_exif_metadata,
    open_and_validate_image,
    render_annotated_png_b64,
)


class EvidenceAnalysisService:
    def __init__(self, detector: ApacheObjectDetector, segmenter: Sam2Segmenter):
        self.detector = detector
        self.segmenter = segmenter
        self._jobs: Dict[str, Dict[str, Any]] = {}
        self._lock = threading.Lock()

    def analyze_image(
        self,
        image_bytes: bytes,
        confidence_threshold: Optional[float] = None,
        prompt_boxes: Optional[List[List[float]]] = None,
        affine_transform: Any = None,
        source_crs: Optional[str] = None,
    ) -> Dict[str, Any]:
        georef = extract_georef_and_preview(image_bytes)
        if georef["image"] is not None:
            img = georef["image"]
            exif = {"has_exif": False, "width": img.width, "height": img.height, "format": "GeoTIFF"}
        else:
            img = open_and_validate_image(image_bytes)
            exif = extract_exif_metadata(image_bytes)

        eff_transform = affine_transform if affine_transform is not None else georef["transform"]
        eff_crs = source_crs if source_crs else georef["crs"]
        input_mode = (
            "GEOREFERENCED_AERIAL"
            if (affine_transform is not None and source_crs and georef["input_mode"] == "FIELD_PHOTO")
            else georef["input_mode"]
        )

        det_result = self.detector.detect(img, threshold=confidence_threshold)

        boxes = prompt_boxes if prompt_boxes else [d["bbox_xyxy"] for d in det_result["detections"]]
        det_ids = [d["detection_id"] for d in det_result["detections"]] if not prompt_boxes else None

        seg_result = self.segmenter.segment_boxes(img, boxes, detection_ids=det_ids, return_masks=True)
        binary_masks = seg_result.pop("_binary_masks", [])

        polygons_generated = 0
        for idx, seg in enumerate(seg_result.get("segments", [])):
            mask = binary_masks[idx] if idx < len(binary_masks) else None
            poly = mask_to_epsg4326_geojson(mask, eff_transform, eff_crs) if (eff_transform is not None and eff_crs) else None
            seg["polygon_geojson"] = poly
            seg["crs"] = "EPSG:4326" if poly is not None else None
            if poly is not None:
                polygons_generated += 1

        annotated_b64 = render_annotated_png_b64(img, det_result["detections"])

        det_ok = det_result.get("model_status") == "LOADED"
        seg_ok = seg_result.get("model_status") in ("LOADED", "SKIPPED_NO_PROMPTS")
        if not det_ok and not seg_ok:
            pipeline_status = "MODEL_UNAVAILABLE"
        elif det_ok and not seg_ok:
            pipeline_status = "DETECTION_ONLY"
        elif eff_transform is None or not eff_crs:
            pipeline_status = "COMPLETED_NO_GEOREFERENCING"
        else:
            pipeline_status = "COMPLETED_GEOREFERENCED"

        return {
            "pipeline_status": pipeline_status,
            "input_mode": input_mode,
            "georeferencing_available": bool(eff_transform is not None and eff_crs),
            "source_crs": eff_crs,
            "polygons_generated": polygons_generated,
            "image_width": img.width,
            "image_height": img.height,
            "exif": exif,
            "detection": det_result,
            "segmentation": seg_result,
            "annotated_image_png_b64": annotated_b64,
            "scientific_disclaimer": (
                "Computer vision detections and SAM 2 masks reflect only objects visible in this image. "
                "Ordinary field photographs without affine georeferencing do not yield site-wide tree counts or crown polygons."
            ),
        }

    def submit_async_job(
        self,
        image_bytes: bytes,
        confidence_threshold: Optional[float] = None,
    ) -> Dict[str, Any]:
        job_id = str(uuid.uuid4())
        with self._lock:
            self._jobs[job_id] = {"job_id": job_id, "status": "QUEUED", "result": None, "error": None}

        def _worker():
            with self._lock:
                self._jobs[job_id]["status"] = "PROCESSING"
            try:
                res = self.analyze_image(image_bytes, confidence_threshold=confidence_threshold)
                with self._lock:
                    self._jobs[job_id]["status"] = "COMPLETED"
                    self._jobs[job_id]["result"] = res
            except Exception as exc:
                with self._lock:
                    self._jobs[job_id]["status"] = "FAILED"
                    self._jobs[job_id]["error"] = str(exc)

        threading.Thread(target=_worker, daemon=True).start()
        return {"job_id": job_id, "status": "QUEUED"}

    def get_job(self, job_id: str) -> Optional[Dict[str, Any]]:
        with self._lock:
            return self._jobs.get(job_id)
