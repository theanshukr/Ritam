import numpy as np
import pytest
import rasterio
from rasterio.io import MemoryFile
from rasterio.transform import from_bounds
from app.processor import compute_change_detection, compute_ndvi_stats, process_geotiff_bytes, validate_crs


def test_validate_crs():
    assert validate_crs("EPSG:4326") == "EPSG:4326"
    with pytest.raises(ValueError):
        validate_crs("")


def test_ndvi_cloud_masking_and_nodata():
    red = np.array([[100.0, 200.0], [300.0, -9999.0]])
    nir = np.array([[500.0, 200.0], [900.0, -9999.0]])
    scl = np.array([[4, 9], [4, 4]])
    stats = compute_ndvi_stats(red, nir, scl_band=scl, nodata_value=-9999.0)
    assert stats["valid_pixel_count"] == 2
    assert 0.58 <= stats["ndvi_mean"] <= 0.59


def test_real_geotiff_open_clip_mask_ndvi_and_output():
    # Create a real 3-band (Red, NIR, SCL) EPSG:4326 GeoTIFF in memory
    red = np.full((10, 10), 200.0, dtype=np.float32)
    nir = np.full((10, 10), 800.0, dtype=np.float32)
    scl = np.full((10, 10), 4, dtype=np.float32)  # Vegetation class 4
    scl[0:2, 0:2] = 9  # Cloud class 9

    transform = from_bounds(77.50, 28.70, 77.54, 28.74, 10, 10)
    with MemoryFile() as mem:
        with mem.open(
            driver="GTiff", height=10, width=10, count=3,
            dtype="float32", crs="EPSG:4326", transform=transform, nodata=-9999.0
        ) as dst:
            dst.write(red, 1)
            dst.write(nir, 2)
            dst.write(scl, 3)
        tiff_bytes = mem.read()

    boundary = {
        "type": "Polygon",
        "coordinates": [[[77.505, 28.705], [77.535, 28.705], [77.535, 28.735], [77.505, 28.735], [77.505, 28.705]]]
    }
    stats = process_geotiff_bytes(tiff_bytes, boundary_geojson=boundary)
    assert stats["crs"] == "EPSG:4326"
    assert stats["source_bands"] == 3
    assert stats["valid_pixel_count"] > 0
    assert 0.59 <= stats["ndvi_mean"] <= 0.61  # (800-200)/(800+200) = 0.60
    assert stats["output_geotiff_bytes_len"] > 0


def test_change_detection_decline_gain_stable_and_ndwi():
    transform = from_bounds(77.50, 28.70, 77.54, 28.74, 4, 4)

    def make_tiff(red_val, nir_val, green_val, scl_val=4):
        red = np.full((4, 4), red_val, dtype=np.float32)
        nir = np.full((4, 4), nir_val, dtype=np.float32)
        scl = np.full((4, 4), scl_val, dtype=np.float32)
        green = np.full((4, 4), green_val, dtype=np.float32)
        with MemoryFile() as mem:
            with mem.open(
                driver="GTiff", height=4, width=4, count=4,
                dtype="float32", crs="EPSG:4326", transform=transform, nodata=-9999.0
            ) as dst:
                dst.write(red, 1)
                dst.write(nir, 2)
                dst.write(scl, 3)
                dst.write(green, 4)
            return mem.read()

    # Baseline NDVI = (800-200)/(800+200) = 0.60 everywhere
    base_bytes = make_tiff(200.0, 800.0, 300.0)

    # Current: top 2 rows decline to NDVI (300-250)/(300+250)=0.0909 (delta = -0.5091)
    # row 2 stable at 0.60, row 3 gain to (900-100)/(900+100)=0.80 (delta = +0.20)
    red_c = np.full((4, 4), 200.0, dtype=np.float32)
    nir_c = np.full((4, 4), 800.0, dtype=np.float32)
    scl_c = np.full((4, 4), 4, dtype=np.float32)
    green_c = np.full((4, 4), 300.0, dtype=np.float32)
    red_c[0:2, :] = 250.0
    nir_c[0:2, :] = 300.0
    red_c[3, :] = 100.0
    nir_c[3, :] = 900.0
    with MemoryFile() as mem:
        with mem.open(
            driver="GTiff", height=4, width=4, count=4,
            dtype="float32", crs="EPSG:4326", transform=transform, nodata=-9999.0
        ) as dst:
            dst.write(red_c, 1)
            dst.write(nir_c, 2)
            dst.write(scl_c, 3)
            dst.write(green_c, 4)
        curr_bytes = mem.read()

    res = compute_change_detection(base_bytes, curr_bytes, decline_threshold=-0.15, gain_threshold=0.15)
    assert res["valid_pixel_count"] == 16
    assert res["decline_pixel_count"] == 8
    assert res["stable_pixel_count"] == 4
    assert res["gain_pixel_count"] == 4
    assert res["decline_pct"] == 50.0
    assert res["gain_pct"] == 25.0
    assert res["stable_pct"] == 25.0
    assert res["evidence_quality"] == "HIGH"
    assert res["water_metrics"] is not None
    assert len(res["change_zones"]) >= 2
    assert len(res["output_change_geotiff_b64"]) > 0
