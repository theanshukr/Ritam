import json
from pathlib import Path
from typing import Any, Dict, List, Optional
from fastapi import FastAPI, File, Form, HTTPException, UploadFile

from app.config import get_settings
from app.models.model_registry import ModelRegistry
from app.models.rtdetr_detector import ApacheObjectDetector
from app.models.sam2_segmenter import Sam2Segmenter
from app.models.tree_taxonomy import TREE_CLASS_DEFINITIONS, TREE_CLASS_ID_TO_NAME
from app.services.evidence_analysis_service import EvidenceAnalysisService
from app.services.image_processing_service import open_and_validate_image, render_annotated_png_b64
from tree_intelligence.inference_pipeline import router as tree_intelligence_router

settings = get_settings()
registry = ModelRegistry(settings.model_registry_path)
detector = ApacheObjectDetector(settings)
segmenter = Sam2Segmenter(settings)
analysis_service = EvidenceAnalysisService(detector, segmenter)

app = FastAPI(title="RITAM Computer Vision Service (Apache-2.0)", version=settings.service_version)
app.include_router(tree_intelligence_router)


@app.get("/health")
def health() -> Dict[str, Any]:
    return {
        "status": "UP",
        "service": "ritam-vision-service",
        "version": settings.service_version,
        "license_compliance": "Apache-2.0 (no AGPL-3.0 ultralytics)",
    }


@app.get("/models/status")
def models_status() -> Dict[str, Any]:
    return {
        "detector": detector.status,
        "segmenter": segmenter.status,
        "tree_taxonomy": TREE_CLASS_ID_TO_NAME,
    }


@app.get("/models/registry")
def models_registry() -> Dict[str, Any]:
    return {
        "active_detector": registry.get_active_detector(),
        "active_segmenter": registry.get_active_segmenter(),
        "models": registry.list_models(),
        "class_definitions": TREE_CLASS_DEFINITIONS,
    }


@app.get("/datasets/status")
def datasets_status() -> Dict[str, Any]:
    repo_root = Path(__file__).resolve().parents[3]
    det_dir = repo_root / "ai" / "datasets" / "tree_detection"
    seg_dir = repo_root / "ai" / "datasets" / "tree_segmentation"

    def _count_images(base: Path) -> Dict[str, int]:
        out: Dict[str, int] = {}
        for split in ("train", "validation", "test"):
            split_dir = base / "images" / split
            out[split] = len([p for p in split_dir.glob("*") if p.is_file()]) if split_dir.exists() else 0
        return out

    det_counts = _count_images(det_dir)
    seg_counts = _count_images(seg_dir)
    ready = sum(det_counts.values()) > 0
    return {
        "dataset_ready": ready,
        "status": "READY" if ready else "BLOCKED_BY_DATASET",
        "tree_detection": {"path": "ai/datasets/tree_detection", "image_counts": det_counts},
        "tree_segmentation": {"path": "ai/datasets/tree_segmentation", "image_counts": seg_counts},
    }


@app.post("/detect")
async def detect_objects(
    file: UploadFile = File(...),
    confidence_threshold: Optional[float] = Form(default=None),
    iou_threshold: Optional[float] = Form(default=None),
) -> Dict[str, Any]:
    try:
        raw = await file.read()
        img = open_and_validate_image(raw)
        result = detector.detect(img, threshold=confidence_threshold, iou_threshold=iou_threshold)
        result["annotated_image_png_b64"] = render_annotated_png_b64(img, result["detections"])
        return result
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc))


@app.post("/segment")
async def segment_image(
    file: UploadFile = File(...),
    boxes_json: str = Form(default="[]"),
) -> Dict[str, Any]:
    try:
        raw = await file.read()
        img = open_and_validate_image(raw)
        boxes: List[List[float]] = json.loads(boxes_json)
        return segmenter.segment_boxes(img, boxes)
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc))


@app.post("/analyze-evidence")
async def analyze_evidence(
    file: UploadFile = File(...),
    confidence_threshold: Optional[float] = Form(default=None),
    async_mode: bool = Form(default=False),
) -> Dict[str, Any]:
    try:
        raw = await file.read()
        if async_mode:
            open_and_validate_image(raw)
            return analysis_service.submit_async_job(raw, confidence_threshold=confidence_threshold)
        return analysis_service.analyze_image(raw, confidence_threshold=confidence_threshold)
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc))


@app.get("/jobs/{job_id}")
def get_job(job_id: str) -> Dict[str, Any]:
    job = analysis_service.get_job(job_id)
    if job is None:
        raise HTTPException(status_code=404, detail="Vision job not found")
    return job
