import io
import numpy as np
import rasterio
from rasterio.transform import from_origin
from fastapi.testclient import TestClient

from app.main import app
from tree_intelligence.crown_postprocessor import project_tile_detections_to_4326
from tree_intelligence.image_coregistration import coregister_imagery_bytes
from tree_intelligence.image_validator import compute_valid_comparison_footprint, validate_imagery_bytes
from tree_intelligence.temporal_matcher import match_temporal_crowns

client = TestClient(app)


def _textured_scene(height: int = 256, width: int = 256, seed: int = 7) -> np.ndarray:
    """Generates a deterministic high-texture synthetic RGB scene with distinct tree-like blobs."""
    rng = np.random.default_rng(seed)
    base = np.zeros((3, height, width), dtype=np.uint8)
    # Textured ground + distinct structural landmarks so Harris + NCC can lock reliably
    yy, xx = np.mgrid[0:height, 0:width]
    pattern = (
        40 * np.sin(xx / 7.0) * np.cos(yy / 9.0)
        + 35 * np.sin((xx + yy) / 11.0)
        + rng.normal(0, 8, size=(height, width))
    )
    for c, offset in enumerate([90, 125, 80]):
        base[c] = np.clip(offset + pattern, 15, 240).astype(np.uint8)

    # Add crisp tree-crown circles & road/building corners across the scene
    centers = [(50, 50), (120, 60), (190, 55), (60, 130), (130, 135), (200, 140), (70, 200), (150, 205), (210, 195)]
    for cx, cy in centers:
        dist2 = (xx - cx) ** 2 + (yy - cy) ** 2
        mask = dist2 <= 100
        base[0][mask] = 45
        base[1][mask] = 175
        base[2][mask] = 55
        # Bright sunlit rim on one side
        rim = (dist2 <= 100) & (dist2 >= 64) & (xx < cx)
        base[1][rim] = 220
    return base


def _to_geotiff(
    arr: np.ndarray,
    origin_x: float = 746100.0,
    origin_y: float = 3179600.0,
    gsd_m: float = 0.10,
    crs: str | None = "EPSG:32643",
    nodata: int | None = None,
) -> bytes:
    _, h, w = arr.shape
    tf = from_origin(origin_x, origin_y, gsd_m, gsd_m) if crs is not None else None
    buf = io.BytesIO()
    with rasterio.open(
        buf, "w", driver="GTiff", height=h, width=w, count=3, dtype="uint8",
        crs=crs, transform=tf, nodata=nodata
    ) as dst:
        dst.write(arr)
    return buf.getvalue()


def _crown_at_pixel(px: int, py: int, origin_x: float = 746100.0, origin_y: float = 3179600.0, gsd_m: float = 0.10) -> dict:
    mask = np.zeros((256, 256), dtype=bool)
    mask[py - 10 : py + 10, px - 10 : px + 10] = True
    tf = from_origin(origin_x, origin_y, gsd_m, gsd_m)
    out = project_tile_detections_to_4326(
        [{"confidence": 0.92, "bbox_tile_xyxy": [px - 10, py - 10, px + 10, py + 10], "mask": mask}],
        tf, "EPSG:32643", 0, 0,
    )
    crown = out["crowns"][0]
    crown["detection_id"] = f"crown-{px}-{py}"
    return crown


def test_coregistration_identical_and_1m_and_5m_shifts():
    scene = _textured_scene(256, 256)
    base_bytes = _to_geotiff(scene, origin_x=746100.0, origin_y=3179600.0, gsd_m=0.10)

    # 1. Identical images
    reg_id = coregister_imagery_bytes(base_bytes, base_bytes, transform_model="similarity")
    assert reg_id["processing_status"] == "REGISTERED"
    assert reg_id["residual_error_m"] <= 0.25
    assert reg_id["estimated_shift_m"] <= 0.25

    # 2. Image shifted by 1 m (10 pixels at 0.10 m/px) in world coordinates
    # World metadata says current origin is shifted +1.0 m east while pixel content matches
    shift1_bytes = _to_geotiff(scene, origin_x=746101.0, origin_y=3179600.0, gsd_m=0.10)
    reg_1m = coregister_imagery_bytes(base_bytes, shift1_bytes, transform_model="similarity")
    assert reg_1m["processing_status"] == "REGISTERED"
    assert 0.5 <= reg_1m["estimated_shift_m"] <= 1.5
    assert reg_1m["residual_error_m"] <= 0.5

    # 3. Image shifted by 5 m (beyond default 3.5 m matching threshold!)
    shift5_bytes = _to_geotiff(scene, origin_x=746105.0, origin_y=3179600.0, gsd_m=0.10)
    reg_5m = coregister_imagery_bytes(base_bytes, shift5_bytes, transform_model="similarity")
    assert reg_5m["processing_status"] == "REGISTERED"
    assert 4.4 <= reg_5m["estimated_shift_m"] <= 5.6

    # Without co-registration, a 5 m shift causes the same tree to be falsely classified as POTENTIAL_LOSS
    hist_crown = _crown_at_pixel(130, 135, origin_x=746100.0, origin_y=3179600.0, gsd_m=0.10)
    curr_crown_shifted = _crown_at_pixel(130, 135, origin_x=746105.0, origin_y=3179600.0, gsd_m=0.10)
    unreg_cmp = match_temporal_crowns([hist_crown], [curr_crown_shifted], max_centroid_dist_m=3.5)
    assert unreg_cmp["summary"]["potential_loss_count"] == 1

    # With co-registration, the 5 m shifted tree is accurately aligned and matched as PERSISTENT
    reg_cmp = match_temporal_crowns(
        [hist_crown],
        [curr_crown_shifted],
        max_centroid_dist_m=2.0,
        registration_result=reg_5m,
    )
    assert reg_cmp["comparison_status"] == "COMPLETED"
    assert reg_cmp["summary"]["persistent_crown_count"] == 1
    assert reg_cmp["summary"]["potential_loss_count"] == 0


def test_nodata_clouds_partial_overlap_and_insufficient_coverage():
    scene = _textured_scene(256, 256)
    # Historical image has NoData on top 30 rows
    arr_hist = scene.copy()
    arr_hist[:, :30, :] = 0
    hist_bytes = _to_geotiff(arr_hist, nodata=0)

    # Current image has NoData on right 40 cols
    arr_curr = scene.copy()
    arr_curr[:, :, -40:] = 0
    curr_bytes = _to_geotiff(arr_curr, nodata=0)

    v_h = validate_imagery_bytes(hist_bytes)
    v_c = validate_imagery_bytes(curr_bytes)
    assert v_h["eligible_for_detectree2"] is True
    assert v_c["eligible_for_detectree2"] is True
    assert v_h["valid_footprint_4326"] is not None
    assert v_h["excluded_nodata_footprint_4326"] is not None
    assert v_h["excluded_area_sqm"] > 0

    # Crown inside current NoData region (col 235) must NOT become POTENTIAL_LOSS
    crown_valid = _crown_at_pixel(120, 120)
    crown_in_curr_nodata = _crown_at_pixel(235, 130)

    cmp_nd = match_temporal_crowns(
        [crown_valid, crown_in_curr_nodata],
        [crown_valid],
        baseline_valid_footprint_geojson=v_h["valid_footprint_4326"],
        current_valid_footprint_geojson=v_c["valid_footprint_4326"],
        min_coverage_pct=20.0,
    )
    assert cmp_nd["comparison_status"] == "COMPLETED"
    assert cmp_nd["summary"]["persistent_crown_count"] == 1
    assert cmp_nd["summary"]["potential_loss_count"] == 0
    assert cmp_nd["summary"]["outside_valid_comparison_count"] == 1
    assert cmp_nd["coverage"]["excluded_area_sqm"] > 0

    # Clouds masking out crown_valid -> excluded as OUTSIDE_VALID_COMPARISON
    cloud_mask = crown_valid["crown_geometry"]
    cmp_cloud = match_temporal_crowns(
        [crown_valid],
        [],
        baseline_valid_footprint_geojson=v_h["valid_footprint_4326"],
        current_valid_footprint_geojson=v_c["valid_footprint_4326"],
        current_cloud_mask_geojson=cloud_mask,
        min_coverage_pct=20.0,
    )
    assert cmp_cloud["summary"]["potential_loss_count"] == 0
    assert cmp_cloud["summary"]["outside_valid_comparison_count"] == 1

    # Partial overlap / missing historical coverage below min_coverage_pct -> INSUFFICIENT_EVIDENCE
    far_bytes = _to_geotiff(scene, origin_x=746123.0, origin_y=3179600.0, gsd_m=0.10)  # ~2.6m overlap out of 25.6m
    v_far = validate_imagery_bytes(far_bytes)
    cov_low = compute_valid_comparison_footprint(
        v_h["valid_footprint_4326"], v_far["valid_footprint_4326"], min_coverage_pct=50.0
    )
    assert cov_low["status"] == "INSUFFICIENT_EVIDENCE"

    cmp_insuff = match_temporal_crowns(
        [crown_valid], [],
        baseline_valid_footprint_geojson=v_h["valid_footprint_4326"],
        current_valid_footprint_geojson=v_far["valid_footprint_4326"],
        min_coverage_pct=50.0,
    )
    assert cmp_insuff["comparison_status"] == "INSUFFICIENT_EVIDENCE"
    assert cmp_insuff["summary"]["potential_loss_count"] == 0


def test_incorrect_crs_failed_registration_and_api_endpoint():
    scene = _textured_scene(256, 256)
    no_crs_bytes = _to_geotiff(scene, crs=None)
    v_bad = validate_imagery_bytes(no_crs_bytes)
    assert v_bad["quality_status"] == "INVALID_GEOREFERENCING"

    good_bytes = _to_geotiff(scene)
    reg_bad_crs = coregister_imagery_bytes(good_bytes, no_crs_bytes)
    assert reg_bad_crs["processing_status"] == "REGISTRATION_FAILED"

    # Completely uncorrelated noise image -> REGISTRATION_FAILED
    noise = np.random.default_rng(999).integers(0, 255, size=(3, 256, 256), dtype=np.uint8)
    noise_bytes = _to_geotiff(noise)
    reg_fail = coregister_imagery_bytes(good_bytes, noise_bytes)
    assert reg_fail["processing_status"] == "REGISTRATION_FAILED"

    # Failed registration must reject temporal comparison
    crown = _crown_at_pixel(120, 120)
    rejected = match_temporal_crowns([crown], [], registration_result=reg_fail)
    assert rejected["comparison_status"] == "REGISTRATION_FAILED"
    assert rejected["summary"]["potential_loss_count"] == 0

    # FastAPI /tree-intelligence/coregister endpoint check
    resp = client.post(
        "/tree-intelligence/coregister",
        files={
            "baseline_file": ("base.tif", good_bytes, "image/tiff"),
            "current_file": ("shift.tif", _to_geotiff(scene, origin_x=746101.0), "image/tiff"),
        },
        data={"transform_model": "similarity", "max_rmse_m": "1.5"},
    )
    assert resp.status_code == 200
    assert resp.json()["processing_status"] == "REGISTERED"
