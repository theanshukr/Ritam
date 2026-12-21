import io
import numpy as np
import rasterio
from rasterio.transform import from_origin
from fastapi.testclient import TestClient

from app.main import app
from tree_intelligence.crown_postprocessor import deduplicate_cross_tile_crowns, project_tile_detections_to_4326
from tree_intelligence.detectree2_adapter import Detectree2Adapter
from tree_intelligence.image_tiler import generate_overlapping_tiles
from tree_intelligence.image_validator import check_dataset_comparability, validate_imagery_bytes
from tree_intelligence.inference_pipeline import run_detectree2_pipeline
from tree_intelligence.temporal_matcher import match_temporal_crowns

client = TestClient(app)


def _make_geotiff(gsd_m: float = 0.05, width: int = 128, height: int = 128, crs: str = "EPSG:32643", nodata_pct: float = 0.0) -> bytes:
    arr = np.full((3, height, width), 110, dtype=np.uint8)
    if nodata_pct > 0:
        cutoff = int(height * (nodata_pct / 100.0))
        arr[:, :cutoff, :] = 0
    tf = from_origin(746100.0, 3179600.0, gsd_m, gsd_m)
    buf = io.BytesIO()
    with rasterio.open(buf, "w", driver="GTiff", height=height, width=width, count=3, dtype="uint8", crs=crs, transform=tf, nodata=0 if nodata_pct > 0 else None) as dst:
        dst.write(arr)
    return buf.getvalue()


def test_imagery_validation_and_routing_rules():
    uav = _make_geotiff(gsd_m=0.05)
    v_uav = validate_imagery_bytes(uav)
    assert v_uav["eligible_for_detectree2"] is True
    assert v_uav["routing_target"] == "DETECTREE2_CROWN_PIPELINE"

    s2 = _make_geotiff(gsd_m=10.0)
    v_s2 = validate_imagery_bytes(s2)
    assert v_s2["eligible_for_detectree2"] is False
    assert v_s2["quality_status"] == "UNSUPPORTED_RESOLUTION"
    assert v_s2["routing_target"] == "SENTINEL2_VEGETATION_PIPELINE"

    high_nodata = _make_geotiff(gsd_m=0.05, nodata_pct=60.0)
    v_nd = validate_imagery_bytes(high_nodata)
    assert v_nd["eligible_for_detectree2"] is False
    assert v_nd["quality_status"] == "INSUFFICIENT_IMAGE_QUALITY"

    comp_bad = check_dataset_comparability(v_s2, v_uav)
    assert comp_bad["comparable"] is False
    assert comp_bad["status"] == "INCOMPARABLE_IMAGERY"


def test_tiling_projection_dedup_and_temporal_matching():
    uav = _make_geotiff(gsd_m=0.05, width=128, height=128)
    tiles = list(generate_overlapping_tiles(uav, tile_size=80, overlap=16))
    assert len(tiles) == 4

    # Project two crowns from tile 0 and tile 1 (including one cross-tile duplicate)
    _, x0, y0, tf0 = tiles[0]
    m1 = np.zeros((80, 80), dtype=bool); m1[20:40, 20:40] = True
    m2 = np.zeros((80, 80), dtype=bool); m2[20:40, 20:40] = True  # duplicate
    m3 = np.zeros((80, 80), dtype=bool); m3[55:75, 55:75] = True  # distinct crown
    proj = project_tile_detections_to_4326(
        [
            {"confidence": 0.92, "bbox_tile_xyxy": [20, 20, 40, 40], "mask": m1},
            {"confidence": 0.75, "bbox_tile_xyxy": [20, 20, 40, 40], "mask": m2},
            {"confidence": 0.88, "bbox_tile_xyxy": [55, 55, 75, 75], "mask": m3},
        ],
        tf0, "EPSG:32643", x0, y0,
    )
    dedup = deduplicate_cross_tile_crowns(proj["crowns"], iou_threshold=0.45)
    assert dedup["total_detected_crown_count"] == 2
    assert dedup["rejected_detections"] == 1
    assert dedup["total_crown_covered_area_sqm"] > 0

    # Temporal comparison: keep crown-0, lose crown-1, add a new crown
    hist = dedup["crowns"]
    curr = [hist[0], {**hist[1], "detection_id": "new-1", "crown_geometry": {
        "type": "Polygon",
        "coordinates": [[[77.5200, 28.7200], [77.52002, 28.7200], [77.52002, 28.72002], [77.5200, 28.72002], [77.5200, 28.7200]]]
    }}]
    res = match_temporal_crowns(hist, curr)
    assert res["summary"]["persistent_crown_count"] == 1
    assert res["summary"]["potential_loss_count"] == 1
    assert res["summary"]["potential_new_growth_count"] == 1
    assert len(res["anomalies"]) == 2


def test_detectree2_adapter_honest_status_and_fastapi_routes():
    class StubAdapter(Detectree2Adapter):
        def ensure_loaded(self) -> bool:
            return True

        def predict_tile(self, rgb_tile, confidence_threshold=0.35):
            m = np.zeros(rgb_tile.shape[:2], dtype=bool)
            m[10:30, 10:30] = True
            return {"model_status": "LOADED", "detections": [{"label": "detected_tree_crown", "confidence": 0.91, "bbox_tile_xyxy": [10, 10, 30, 30], "mask": m}]}

    uav = _make_geotiff(gsd_m=0.05, width=64, height=64)
    out = run_detectree2_pipeline(uav, adapter=StubAdapter(), tile_size=64, overlap=0)
    assert out["pipeline_status"] == "COMPLETED"
    assert out["total_detected_crown_count"] == 1
    assert out["crowns"][0]["crown_geometry"]["type"] in ("Polygon", "MultiPolygon")

    r_models = client.get("/tree-intelligence/models")
    assert r_models.status_code == 200
    assert "230103_randresize_full" in r_models.json()["catalog"]

    r_val = client.post("/tree-intelligence/validate-imagery", files={"file": ("s2.tif", _make_geotiff(gsd_m=10.0), "image/tiff")})
    assert r_val.status_code == 200
    assert r_val.json()["routing_target"] == "SENTINEL2_VEGETATION_PIPELINE"
