import time
from typing import Any, Dict, List, Optional
from fastapi import APIRouter, Body, File, Form, HTTPException, UploadFile

from tree_intelligence.crown_postprocessor import deduplicate_cross_tile_crowns, project_tile_detections_to_4326
from tree_intelligence.detectree2_adapter import DETECTREE2_MODEL_CATALOG, Detectree2Adapter
from tree_intelligence.image_coregistration import coregister_imagery_bytes
from tree_intelligence.image_tiler import generate_overlapping_tiles
from tree_intelligence.image_validator import DEFAULT_MIN_COMPARISON_COVERAGE_PCT, check_dataset_comparability, validate_imagery_bytes
from tree_intelligence.temporal_matcher import match_temporal_crowns

router = APIRouter(prefix="/tree-intelligence", tags=["Detectree2 Tree Intelligence"])
_default_adapter = Detectree2Adapter()


def run_detectree2_pipeline(
    raw_bytes: bytes,
    adapter: Optional[Detectree2Adapter] = None,
    confidence_threshold: float = 0.35,
    tile_size: int = 512,
    overlap: int = 64,
    max_gsd_m: float = 0.25,
) -> Dict[str, Any]:
    t0 = time.perf_counter()
    validation = validate_imagery_bytes(raw_bytes, max_detectree2_gsd_m=max_gsd_m)
    if not validation.get("eligible_for_detectree2"):
        return {
            "pipeline_status": validation["quality_status"],
            "routing_target": validation["routing_target"],
            "validation": validation,
            "crowns": [],
            "total_detected_crown_count": 0,
            "processing_ms": int((time.perf_counter() - t0) * 1000),
        }

    eff_adapter = adapter or _default_adapter
    if not eff_adapter.ensure_loaded():
        return {
            "pipeline_status": "DETECTREE2_UNAVAILABLE",
            "routing_target": validation["routing_target"],
            "validation": validation,
            "model_status": eff_adapter.status,
            "crowns": [],
            "total_detected_crown_count": 0,
            "processing_ms": int((time.perf_counter() - t0) * 1000),
        }

    all_crowns: List[Dict[str, Any]] = []
    rejected_total = 0
    tiles_processed = 0
    for rgb_tile, x_off, y_off, tile_tf in generate_overlapping_tiles(raw_bytes, tile_size=tile_size, overlap=overlap):
        tiles_processed += 1
        pred = eff_adapter.predict_tile(rgb_tile, confidence_threshold=confidence_threshold)
        proj = project_tile_detections_to_4326(
            pred.get("detections", []), tile_tf, validation["crs"], x_off, y_off
        )
        all_crowns.extend(proj["crowns"])
        rejected_total += proj["rejected"]

    dedup = deduplicate_cross_tile_crowns(all_crowns)
    dedup["rejected_detections"] += rejected_total
    return {
        "pipeline_status": "COMPLETED",
        "routing_target": validation["routing_target"],
        "validation": validation,
        "model_status": eff_adapter.status,
        "tiles_processed": tiles_processed,
        **dedup,
        "processing_ms": int((time.perf_counter() - t0) * 1000),
    }


@router.get("/models")
def list_detectree2_models() -> Dict[str, Any]:
    return {
        "active_model": _default_adapter.status,
        "catalog": DETECTREE2_MODEL_CATALOG,
    }


@router.post("/validate-imagery")
async def validate_imagery_endpoint(
    file: UploadFile = File(...),
    max_gsd_m: float = Form(default=0.25),
) -> Dict[str, Any]:
    raw = await file.read()
    return validate_imagery_bytes(raw, max_detectree2_gsd_m=max_gsd_m)


@router.post("/detect-crowns")
async def detect_crowns_endpoint(
    file: UploadFile = File(...),
    confidence_threshold: float = Form(default=0.35),
    tile_size: int = Form(default=512),
    overlap: int = Form(default=64),
    max_gsd_m: float = Form(default=0.25),
) -> Dict[str, Any]:
    raw = await file.read()
    return run_detectree2_pipeline(
        raw,
        confidence_threshold=confidence_threshold,
        tile_size=tile_size,
        overlap=overlap,
        max_gsd_m=max_gsd_m,
    )


@router.post("/coregister")
async def coregister_endpoint(
    baseline_file: UploadFile = File(...),
    current_file: UploadFile = File(...),
    transform_model: str = Form(default="similarity"),
    max_rmse_m: float = Form(default=1.5),
    min_inliers: int = Form(default=4),
    min_confidence: float = Form(default=0.45),
) -> Dict[str, Any]:
    b_bytes = await baseline_file.read()
    c_bytes = await current_file.read()
    return coregister_imagery_bytes(
        b_bytes,
        c_bytes,
        transform_model=transform_model,
        max_rmse_m=max_rmse_m,
        min_inliers=min_inliers,
        min_confidence=min_confidence,
    )


@router.post("/compare-temporal")
def compare_temporal_endpoint(payload: Dict[str, Any] = Body(...)) -> Dict[str, Any]:
    hist = payload.get("historical_crowns", [])
    curr = payload.get("current_crowns", [])
    boundary = payload.get("project_boundary_geojson")
    max_dist = float(payload.get("max_centroid_dist_m", 3.5))
    min_score = float(payload.get("min_match_score", 0.45))
    min_cov = float(payload.get("min_coverage_pct", DEFAULT_MIN_COMPARISON_COVERAGE_PCT))
    if not isinstance(hist, list) or not isinstance(curr, list):
        raise HTTPException(status_code=400, detail="historical_crowns and current_crowns must be arrays")
    return match_temporal_crowns(
        hist,
        curr,
        boundary,
        max_centroid_dist_m=max_dist,
        min_match_score=min_score,
        baseline_valid_footprint_geojson=payload.get("baseline_valid_footprint_geojson"),
        current_valid_footprint_geojson=payload.get("current_valid_footprint_geojson"),
        baseline_cloud_mask_geojson=payload.get("baseline_cloud_mask_geojson"),
        current_cloud_mask_geojson=payload.get("current_cloud_mask_geojson"),
        min_coverage_pct=min_cov,
        registration_result=payload.get("registration_result"),
    )


@router.post("/check-comparability")
def check_comparability_endpoint(payload: Dict[str, Any] = Body(...)) -> Dict[str, Any]:
    min_cov = float(payload.get("min_coverage_pct", DEFAULT_MIN_COMPARISON_COVERAGE_PCT))
    return check_dataset_comparability(payload.get("baseline_meta", {}), payload.get("post_meta", {}), min_coverage_pct=min_cov)
