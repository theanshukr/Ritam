import io
import json
import time
from fastapi.testclient import TestClient
import numpy as np
from PIL import Image
import rasterio
from rasterio.transform import from_origin

from app.main import app
from app.models.rtdetr_detector import postprocess_detections, summarize_counts
from app.models.sam2_segmenter import clean_binary_mask, compute_mask_iou
from app.models.tree_taxonomy import is_tree_specific_class
from app.services.geospatial_polygon_service import extract_georef_and_preview, mask_to_epsg4326_geojson
from training.evaluate_tree_detector import compute_mask_iou_and_dice, evaluate_detection_and_counting


client = TestClient(app)


def _make_sample_png_bytes() -> bytes:
    img = Image.new("RGB", (128, 128), color=(34, 139, 34))
    buf = io.BytesIO()
    img.save(buf, format="PNG")
    return buf.getvalue()


def _make_geotiff_bytes() -> bytes:
    arr = np.full((3, 64, 64), 120, dtype=np.uint8)
    transform = from_origin(746100.0, 3179600.0, 0.05, 0.05)  # 5 cm GSD in UTM 43N
    buf = io.BytesIO()
    with rasterio.open(
        buf,
        "w",
        driver="GTiff",
        height=64,
        width=64,
        count=3,
        dtype="uint8",
        crs="EPSG:32643",
        transform=transform,
    ) as dst:
        dst.write(arr)
    return buf.getvalue()


def test_health_registry_and_datasets_status():
    h = client.get("/health")
    assert h.status_code == 200
    assert "Apache-2.0" in h.json()["license_compliance"]

    s = client.get("/models/status")
    assert s.status_code == 200
    assert s.json()["detector"]["license"] == "Apache-2.0"
    assert s.json()["segmenter"]["license"] == "Apache-2.0"

    reg = client.get("/models/registry")
    assert reg.status_code == 200
    assert reg.json()["active_detector"]["model_mode"] == "COCO_PRETRAINED"

    ds = client.get("/datasets/status")
    assert ds.status_code == 200
    assert ds.json()["status"] == "BLOCKED_BY_DATASET"


def test_rtdetr_postprocessing_nms_clipping_and_taxonomy():
    raw = [
        {"class_id": 67, "class_name": "cell phone", "confidence": 0.78, "bbox_xyxy": [10.0, 10.0, 90.0, 90.0]},
        {"class_id": 28, "class_name": "suitcase", "confidence": 0.70, "bbox_xyxy": [10.0, 10.0, 90.0, 90.0]},
        {"class_id": 9, "class_name": "traffic light", "confidence": 0.35, "bbox_xyxy": [10.0, 10.0, 90.0, 90.0]},
        {"class_id": 58, "class_name": "pottedplant", "confidence": 0.65, "bbox_xyxy": [110.0, 110.0, 210.0, 210.0]},
        {"class_id": 0, "class_name": "sapling", "confidence": 0.20, "bbox_xyxy": [0.0, 0.0, 20.0, 20.0]},  # below conf
    ]
    pp = postprocess_detections(raw, image_width=200, image_height=200, conf_threshold=0.35, iou_threshold=0.50, class_agnostic=True)
    assert pp["suppressed_duplicates"] == 2
    assert len(pp["detections"]) == 2
    # Clipped to [0, 200]
    assert pp["detections"][1]["bbox_xyxy"] == [110.0, 110.0, 200.0, 200.0]
    assert pp["detections"][1]["bbox_norm"] == [0.55, 0.55, 1.0, 1.0]
    assert not is_tree_specific_class("pottedplant")

    counts = summarize_counts(pp["detections"], "COCO_PRETRAINED")
    assert counts["tree_count"] == 0
    assert counts["uncertainty_indicator"] == "HIGH_UNCERTAINTY_COCO_WEIGHTS"


def test_sam2_mask_cleaning_and_geotiff_epsg4326_polygonization():
    m1 = np.zeros((64, 64), dtype=bool)
    m1[10:30, 10:30] = True
    m1[0, 0] = True  # single-pixel noise
    cleaned, comps = clean_binary_mask(m1, min_area_pixels=16)
    assert comps == 1
    assert int(cleaned.sum()) == 400
    assert compute_mask_iou(cleaned, cleaned) == 1.0

    gtiff = _make_geotiff_bytes()
    georef = extract_georef_and_preview(gtiff)
    assert georef["input_mode"] == "GEOREFERENCED_GEOTIFF"
    assert georef["crs"] == "EPSG:32643"

    poly = mask_to_epsg4326_geojson(cleaned, georef["transform"], georef["crs"])
    assert poly is not None
    assert poly["type"] in ("Polygon", "MultiPolygon")

    # Ordinary field photo must NOT fabricate geospatial polygons
    png = _make_sample_png_bytes()
    field_georef = extract_georef_and_preview(png)
    assert field_georef["georeferenced"] is False


def test_evaluation_metrics_and_invalid_image():
    resp = client.post("/detect", files={"file": ("bad.png", b"not-an-image", "image/png")})
    assert resp.status_code == 400

    blocked = evaluate_detection_and_counting({}, {})
    assert blocked["status"] == "BLOCKED_BY_DATASET"

    ev = evaluate_detection_and_counting(
        {"img1": [{"class_name": "sapling", "confidence": 0.9, "bbox_xyxy": [0, 0, 10, 10]}]},
        {"img1": [{"class_name": "sapling", "bbox_xyxy": [0, 0, 10, 10]}]},
    )
    assert ev["precision"] == 1.0
    assert ev["recall"] == 1.0
    assert ev["mae"] == 0.0

    m = compute_mask_iou_and_dice(np.ones((4, 4), dtype=bool), np.ones((4, 4), dtype=bool))
    assert m["iou"] == 1.0 and m["dice"] == 1.0


def test_detect_segment_and_analyze_pipeline_and_async():
    png = _make_sample_png_bytes()
    seg = client.post(
        "/segment",
        files={"file": ("sample.png", png, "image/png")},
        data={"boxes_json": json.dumps([[10.0, 10.0, 50.0, 50.0]])},
    )
    assert seg.status_code == 200
    assert len(seg.json()["segments"]) == 1

    ana = client.post("/analyze-evidence", files={"file": ("sample.png", png, "image/png")})
    assert ana.status_code == 200
    data = ana.json()
    assert data["georeferencing_available"] is False
    assert data["polygons_generated"] == 0

    sub = client.post("/analyze-evidence", files={"file": ("sample.png", png, "image/png")}, data={"async_mode": "true"})
    assert sub.status_code == 200
    job_id = sub.json()["job_id"]
    for _ in range(20):
        poll = client.get(f"/jobs/{job_id}")
        assert poll.status_code == 200
        if poll.json()["status"] in ("COMPLETED", "FAILED"):
            assert poll.json()["status"] == "COMPLETED"
            break
        time.sleep(0.1)
